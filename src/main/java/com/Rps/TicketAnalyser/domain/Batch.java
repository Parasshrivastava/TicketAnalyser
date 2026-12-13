package com.Rps.TicketAnalyser.domain;


import com.Rps.TicketAnalyser.model.BatchSnapshot;
import com.Rps.TicketAnalyser.model.TicketResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The live state of ONE async batch.
 *
 * This object is the meeting point of many threads at once:
 *   - 10 worker threads WRITE to it (ticket started, ticket finished)
 *   - HTTP threads READ it (GET /api/batches/{id} polling)
 *   - another HTTP thread may CANCEL it
 *
 * So every mutable field uses a thread-safe tool, each chosen for a reason:
 *
 *   Field                Tool                  Why this one
 *   -------------------  --------------------  ------------------------------------------
 *   counters             AtomicInteger         many threads increment at once
 *   status               AtomicReference       state changes must be check-and-set (CAS)
 *   cancelRequested      volatile boolean      one writer, many readers, just needs VISIBILITY
 *   results              ConcurrentHashMap     many threads put/get per-ticket results
 *   startedAt/finishedAt volatile              written once, read by other threads
 *   tickets              immutable List        never changes, so no protection needed
 */
public class Batch {
    private final String id = UUID.randomUUID().toString();
    private final Instant createdAt = Instant.now();
    private final List<Ticket> tickets;
    private final AtomicReference<BatchStatus> status = new AtomicReference<>(BatchStatus.QUEUED);

    /*
     * volatile: when the cancel endpoint's thread sets this to true, every
     * worker thread is GUARANTEED to see true on its next read.
     *
     * Without volatile, a worker may keep reading a stale cached "false" for a
     * long time, even forever in a tight loop. VolatileVisibilityDemo shows this.
     *
     * Why not AtomicBoolean? We never need "check and set" on it, just
     * "set" (one place) and "read" (many places). volatile is enough.
     */
    private volatile boolean cancelRequested = false;


    private final AtomicInteger completed = new AtomicInteger();   // reached ANY end state
    private final AtomicInteger succeeded = new AtomicInteger();
    private final AtomicInteger failed = new AtomicInteger();
    private final AtomicInteger cancelled = new AtomicInteger();


    // ticketId -> latest result. Starts as PENDING, becomes PROCESSING, then an end state.
    private final Map<String, TicketResult> results = new ConcurrentHashMap<>();

    private volatile Instant startedAt;
    private volatile Instant finishedAt;


    public Batch(List<Ticket> tickets) {
        this.tickets = List.copyOf(tickets);
        for (Ticket t : this.tickets) {
            results.put(t.id(), TicketResult.pending(t));
        }
    }


    // ---------------- called by worker threads ----------------

    /** A worker picked up a ticket. The FIRST one flips the batch to RUNNING. */
    public void markTicketStarted(Ticket t) {
        /*
         * compareAndSet(expected, new): "if status is still QUEUED, set RUNNING".
         * Ten workers may call this at the same instant; exactly ONE wins and
         * sets startedAt. The other nine see false and do nothing.
         * A plain "if (status == QUEUED) status = RUNNING" would be a
         * check-then-act race (Day 2's HashMap lesson again).
         */
        if (status.compareAndSet(BatchStatus.QUEUED, BatchStatus.RUNNING)) {
            startedAt = Instant.now();
        }
        results.put(t.id(), TicketResult.processing(t));
    }


    /** A worker finished a ticket (success, failure or cancelled). */
    public void recordResult(TicketResult r) {
        results.put(r.ticketId(), r);
        switch (r.status()) {
            case SUCCESS -> succeeded.incrementAndGet();
            case FAILED -> failed.incrementAndGet();
            case CANCELLED -> cancelled.incrementAndGet();
            default -> throw new IllegalArgumentException("Not an end state: " + r.status());
        }
        completed.incrementAndGet();
    }

    /** Called ONCE, when every ticket's future has completed. */
    public void finish() {
        finishedAt = Instant.now();
        BatchStatus end = cancelled.get() > 0 ? BatchStatus.CANCELLED : BatchStatus.COMPLETED;
        // Could be QUEUED (every task was rejected) or RUNNING. Either way, move to the end state.
        status.updateAndGet(current -> current.isFinished() ? current : end);
    }


    // ---------------- called by HTTP threads ----------------

    /**
     * Ask the batch to stop. Returns false if it had already finished.
     *
     * This is COOPERATIVE cancellation: we don't kill threads, we raise a flag.
     * Workers check the flag at safe points and skip the LLM call.
     * Tickets already talking to the LLM are allowed to finish; that call is
     * already paid for and half-done.
     */
    public boolean requestCancel() {
        if (status.get().isFinished()) {
            return false;
        }
        cancelRequested = true;
        return true;
    }

    public boolean isCancelRequested() {
        return cancelRequested;
    }

    public BatchSnapshot snapshot() {
        List<TicketResult> ordered = tickets.stream()
                .map(t -> results.get(t.id()))   // keep the input order
                .toList();
        Instant start = startedAt;
        Instant end = finishedAt;
        long elapsedMs = start == null ? 0
                : java.time.Duration.between(start, end != null ? end : Instant.now()).toMillis();

        return new BatchSnapshot(id, status.get(), cancelRequested, tickets.size(),
                completed.get(), succeeded.get(), failed.get(), cancelled.get(),
                tickets.isEmpty() ? 100 : completed.get() * 100 / tickets.size(),
                createdAt, start, end, elapsedMs, ordered);
    }

    public String id() {
        return id;
    }

    public BatchStatus status() {
        return status.get();
    }

    public List<Ticket> tickets() {
        return tickets;
    }

    /** How many tickets are currently in PROCESSING. Handy in tests and logs. */
    long processingCount() {
        return results.values().stream().filter(r -> r.status() == ProcessingStatus.PROCESSING).count();
    }


}

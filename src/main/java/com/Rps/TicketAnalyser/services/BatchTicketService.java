package com.Rps.TicketAnalyser.services;

import com.Rps.TicketAnalyser.ExceptionHandler.TicketCancelledException;
import com.Rps.TicketAnalyser.Repository.BatchRegistry;
import com.Rps.TicketAnalyser.Repository.TicketResultStore;
import com.Rps.TicketAnalyser.domain.*;
import com.Rps.TicketAnalyser.model.BatchResult;
import com.Rps.TicketAnalyser.model.BatchSnapshot;
import com.Rps.TicketAnalyser.model.TicketResult;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import com.Rps.TicketAnalyser.Analyser.TicketAnalyser;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;


/**
 * Processes a batch of tickets in one of three ways (see ProcessingMode).
 *
 * Today the HTTP request still WAITS until the whole batch is done.
 * Day 3 moves this into the background and returns a batch ID immediately.
 */

@Service
public class BatchTicketService {

    private static final org.slf4j.Logger logger = LoggerFactory.getLogger(BatchTicketService.class);

    private final TicketAnalyser analyser;

    private final LlmConcurrencyLimiter limiter;

    private final ExecutorService executorService;

    private final TicketResultStore ticketResultStore;

    private final BatchRegistry registry;

    public BatchTicketService(TicketAnalyser analyser,
                              LlmConcurrencyLimiter limiter,
                              @Qualifier("ticketExecutor") ExecutorService executorService,
                              TicketResultStore ticketResultStore,
                              BatchRegistry registry
    ) {
            this.analyser = analyser;
            this.limiter = limiter;
            this.executorService = executorService;
            this.ticketResultStore = ticketResultStore;
            this.registry = registry;
    }

    /**
     * Start processing in the background and return at once.
     */

    public Batch submitBatch(List<Ticket> tickets) {
        Batch batch = new Batch(tickets);

        // Register BEFORE starting any work, so a GET that arrives a microsecond
        // later already finds the batch.
        registry.register(batch);

        List<CompletableFuture<TicketResult>> futures = new ArrayList<>();

        for (Ticket ticket : batch.tickets()) {
            try {
                futures.add(CompletableFuture.supplyAsync(() -> processOne(ticket,batch), executorService));
            } catch (RejectedExecutionException e) {
                /*
                 * The pool's queue is full (AbortPolicy from ExecutorConfig).
                 * Don't crash the request: mark this ticket FAILED and go on.
                 * Day 4 looks at rejection policies properly.
                 */
                TicketResult result = TicketResult.failure(ticket, "Server busy: work queue is full", 0, 0);
                ticketResultStore.save(result);
                batch.recordResult(result);
            }
        }

        /*
         * whenComplete = "when this finishes, run this callback". It does NOT block.
         *
         * Compare with Day 2, where we called allOf(...).join() and the HTTP
         * thread sat waiting. Here we only REGISTER what should happen at the
         * end, then return immediately. The callback runs later, on whichever
         * worker thread finishes the last ticket.
         */
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .whenComplete((ignored, ex) -> {
                    batch.finish();
                    BatchSnapshot s = batch.snapshot();
                    logger.info("Batch {} {}: {} ok, {} failed, {} cancelled in {} ms [finished on {}]",
                            s.batchId(), s.status(), s.succeeded(), s.failed(), s.cancelled(),
                            s.elapsedMs(), Thread.currentThread().getName());
                });

        logger.info("Batch {} accepted with {} tickets [request thread {} returns now]",
                batch.id(), tickets.size(), Thread.currentThread().getName());
        return batch;

    }


    public BatchResult process(List<Ticket> tickets , ProcessingMode mode){

        limiter.resetStats();
        long start =System.nanoTime();

        List<TicketResult> ticketResults=switch (mode){
            case SEQUENTIAL -> processSequently(tickets);
            case EXECUTOR -> processWithExecutor(tickets);
            case COMPLETABLE_FUTURE -> processWithCompletableFuture(tickets);
        };

        long wallClockMs = (System.nanoTime() - start) / 1_000_000;
        return summarise(mode, ticketResults, wallClockMs);
    }


    // ------------------------------------------------------------------
    // Mode 1: SEQUENTIAL. The baseline we're trying to beat.
    // ------------------------------------------------------------------

    private List<TicketResult> processSequently(List<Ticket> tickets) {
        List<TicketResult> result= new ArrayList<>(tickets.size());
        for(Ticket t :tickets) {
            result.add(processOne(t,null));
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Mode 2: EXECUTOR. Callable + invokeAll + Future (classic Java 5 style).
    // ------------------------------------------------------------------

    private List<TicketResult> processWithExecutor(List<Ticket> tickets) {
        List<Callable<TicketResult>> tasks = new ArrayList<>(tickets.size());
        for(Ticket t : tickets){
            tasks.add(() -> processOne(t,null));
        }
        List<TicketResult> results = new ArrayList<>(tickets.size());
        try{
            List<Future<TicketResult>> futures = executorService.invokeAll((tasks));
            for(int i=0;i<futures.size();i++){
                try {
                    results.add(futures.get(i).get());
                } catch (ExecutionException e) {
                    // Only happens if processOne itself threw. It catches
                    // everything, but we stay defensive anyway.
                    results.add(TicketResult.failure(tickets.get(i), e.getCause().toString(), 0, 0));
                }
            }

        }catch(InterruptedException e){
            logger.error("Batch interrupted\"", e);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Batch processing interrupted", e);
        }catch(Exception e) {
            logger.error("Executor exception", e);
        }
        return results;
    }

    // ------------------------------------------------------------------
    // Mode 3: COMPLETABLE_FUTURE (modern Java 8+ style).
    // ------------------------------------------------------------------


    private List<TicketResult> processWithCompletableFuture(List<Ticket> tickets){


        /*
         * supplyAsync(supplier, executor):
         *   starts running the supplier on OUR pool right away and
         *   returns a CompletableFuture immediately (no waiting).
         *
         * ALWAYS pass the executor. Without it, supplyAsync uses the shared
         * ForkJoinPool.commonPool(), which is sized for CPU work (cores - 1
         * threads) and is shared with the rest of the JVM. Blocking LLM calls
         * there would starve everything else that uses it.
         */


        List<CompletableFuture<TicketResult>> futures = tickets.stream().map(ticket -> CompletableFuture.supplyAsync(() -> processOne(ticket,null), executorService))
                .toList();

        /*
         * allOf(...) = one future that completes when ALL of them complete.
         * join() waits for it. (join() is like get(), but throws an unchecked
         * CompletionException instead of checked exceptions, so it's friendlier in lambdas.)
         */

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

        // Everything is finished, so join() on each one returns instantly.
        // The order matches the input because we kept the futures in a list.
        return futures.stream().map(CompletableFuture::join).toList();

        /*
         * Why CompletableFuture is the "modern" choice: you can CHAIN steps
         * without blocking, e.g.
         *   supplyAsync(() -> analyze(t), executor)
         *       .thenApply(a -> enrich(a))
         *       .orTimeout(10, SECONDS)          // Day 4
         *       .exceptionally(ex -> fallback)   // Day 4
         * Future (mode 2) can only do get(): block and wait.
         */
    }

    // ------------------------------------------------------------------
    // The unit of work: process ONE ticket. Used by all three modes.
    // ------------------------------------------------------------------


    private TicketResult processOne(Ticket ticket ,Batch batch){
        long requestedAt = System.nanoTime();
        /*
         * Why a one-element array? A lambda may only use local variables that
         * are "effectively final" (never reassigned). The array reference never
         * changes, but we can still write into its slot. It's a common trick.
         * The lambda runs on THIS SAME thread (inside limiter.call), so there's
         * no visibility problem here.
         */
        long[] llmStartedAt = {0};
        TicketResult result;
        if (batch != null) {
            // SAFE POINT 1: cancelled while this task sat in the executor queue?
            if (batch.isCancelRequested()) {
                throw new TicketCancelledException();
            }
            batch.markTicketStarted(ticket);
        }
        try {
            TicketAnalysis analysis =limiter.call(()->{

                // SAFE POINT 2: we may have waited a long time for a permit.
                // Check again right before spending money on an LLM call.
                // (Throwing here is fine: the limiter's finally still releases the permit.)
                if (batch != null && batch.isCancelRequested()) {
                    throw new TicketCancelledException();
                }
                llmStartedAt[0] = System.nanoTime(); // permit acquired, LLM call starts now
                return analyser.analyze(ticket);
            });
            long end= System.nanoTime();
            result= TicketResult.success(ticket, analysis,
                    (llmStartedAt[0]-requestedAt)/1_000_000, (end-llmStartedAt[0])/1_000_000);
        }catch (Exception e){
            /*
             * Catch EVERYTHING here so one bad ticket can't fail the whole batch.
             * The failure becomes a FAILED result, which is just data.
             */
            logger.warn("Ticket {} failed: {}", ticket.id(), e.getMessage());
            long end = System.nanoTime();
            long waitEnd = llmStartedAt[0] == 0 ? end : llmStartedAt[0]; // never got a permit?
            result = TicketResult.failure(ticket, e.getMessage(),
                    toMs(waitEnd - requestedAt), toMs(end - waitEnd));
        }
        ticketResultStore.save(result); // ConcurrentHashMap: safe to call from many threads
        if (batch != null) {
            batch.recordResult(result); // updates the atomic progress counters
        }
        return result;
    }

    private static long toMs(long nanos) {
        return nanos / 1_000_000;
    }

    private BatchResult summarise(ProcessingMode mode, List<TicketResult> results, long wallClockMs) {
        long succeeded = results.stream().filter(r -> r.status() == ProcessingStatus.SUCCESS).count();
        long sum = results.stream().mapToLong(TicketResult::llmMs).sum(); // pure LLM time, no waiting
        double speedup = wallClockMs == 0 ? 0 : Math.round(sum * 100.0 / wallClockMs) / 100.0;

        logger.info("Batch {}: {} tickets in {} ms (sequential would be ~{} ms, speedup {}x), peak LLM concurrency {}/{}",
                mode, results.size(), wallClockMs, sum, speedup, limiter.maxObserved(), limiter.maxConcurrent());

        return new BatchResult(mode, results.size(), succeeded, results.size() - succeeded,
                wallClockMs, sum, speedup, limiter.maxConcurrent(), limiter.maxObserved(), results);
    }

}

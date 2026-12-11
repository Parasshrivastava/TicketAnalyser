package com.Rps.TicketAnalyser.model;


import com.Rps.TicketAnalyser.domain.ProcessingStatus;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.domain.TicketAnalysis;

/**
 * The outcome of processing ONE ticket in a batch.
 *
 * Every ticket gets a TicketResult, success or not. A failure becomes data
 * (status FAILED + error message) instead of an exception that would blow up
 * the whole batch. That is the key design decision for batch processing.
 *
 * Timing is split in two, because in a concurrent batch they tell different stories:
 *   waitMs = time spent waiting for an LLM permit (semaphore queue)
 *   llmMs  = time the LLM call itself took
 * Sequential: waitMs is ~0. Concurrent with 3 permits and 20 tickets: most
 * tickets WAIT. That's the rate limit doing its job, and you can see it here.
 *
 * threadName is there purely for learning: look at it in the response and you
 * can SEE which worker thread handled which ticket.
 *
 * Immutable record, so it is safe to hand between threads and store in a
 * shared map.
 */
public record TicketResult(
        String ticketId,
        String subject,
        ProcessingStatus status,
        TicketAnalysis analysis,   // null when FAILED
        String error,              // null when SUCCESS
        long waitMs,
        long llmMs,
        String threadName
) {

    public static TicketResult success(Ticket t, TicketAnalysis a, long waitMs, long llmMs) {
        return new TicketResult(t.id(), t.subject(), ProcessingStatus.SUCCESS, a, null,
                waitMs, llmMs, Thread.currentThread().getName());
    }

    public static TicketResult failure(Ticket t, String error, long waitMs, long llmMs) {
        return new TicketResult(t.id(), t.subject(), ProcessingStatus.FAILED, null, error,
                waitMs, llmMs, Thread.currentThread().getName());
    }
}

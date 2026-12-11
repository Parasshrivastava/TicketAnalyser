package com.Rps.TicketAnalyser.model;



import com.Rps.TicketAnalyser.domain.ProcessingMode;

import java.util.List;

/**
 * Summary of one batch run, with the numbers that prove concurrency works.
 *
 *   wallClockMs        how long the whole batch took from start to finish
 *   sumOfLlmMs         what it WOULD have taken one by one (sum of each ticket's LLM time)
 *   speedup            sumOfLlmMs / wallClockMs  (about 1.0 for SEQUENTIAL)
 *   maxConcurrentLlm   the semaphore's limit
 *   peakConcurrentLlm  how many LLM calls actually overlapped at the peak.
 *                      Must never exceed maxConcurrentLlm.
 */
public record BatchResult(
        ProcessingMode mode,
        int total,
        long succeeded,
        long failed,
        long wallClockMs,
        long sumOfLlmMs,
        double speedup,
        int maxConcurrentLlm,
        int peakConcurrentLlm,
        List<TicketResult> results
) {
}


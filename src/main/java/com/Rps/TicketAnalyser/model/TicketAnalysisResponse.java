package com.Rps.TicketAnalyser.model;

import com.Rps.TicketAnalyser.domain.TicketAnalysis;

/**
 * What the API returns: the analysis plus metadata we attach ourselves.
 *
 * durationMs is here on purpose. Today it shows how slow one LLM call is
 * (roughly 1-5 s). That number is the whole reason for Days 2-7: multiply it by
 * 50 tickets and you see why we need concurrency.
 */
public record TicketAnalysisResponse(
        String ticketId,
        TicketAnalysis analysis,
        String analyzer,
        long durationMs
) {
}
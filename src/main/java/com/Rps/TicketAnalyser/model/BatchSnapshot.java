package com.Rps.TicketAnalyser.model;

import com.Rps.TicketAnalyser.domain.BatchStatus;

import java.time.Instant;
import java.util.List;

public record BatchSnapshot(
        String batchId,
        BatchStatus status,
        boolean cancelRequested,
        int total,
        int completed,
        int succeeded,
        int failed,
        int cancelled,
        int progressPercent,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt,
        long elapsedMs,
        List<TicketResult> results
) {
}

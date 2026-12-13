package com.Rps.TicketAnalyser.domain;

/**
 * Lifecycle of a whole batch:
 *
 *   QUEUED ──first ticket starts──▶ RUNNING ──all tickets finished──▶ COMPLETED
 *                                      │
 *                                      └──cancel requested─────────▶ CANCELLED
 *
 * COMPLETED means "every ticket reached an end state". Some may still be
 * FAILED; check the failed count.
 */
public enum BatchStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    CANCELLED;

    public boolean isFinished() {
        return this == COMPLETED || this == CANCELLED;
    }
}

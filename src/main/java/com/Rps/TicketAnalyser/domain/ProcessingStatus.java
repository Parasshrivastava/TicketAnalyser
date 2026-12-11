package com.Rps.TicketAnalyser.domain;

/**
 * Lifecycle of one ticket inside a batch.
 * Today we only produce SUCCESS and FAILED. PENDING, PROCESSING and CANCELLED
 * get used on Day 3 when the batch runs in the background and can be cancelled.
 */
public enum ProcessingStatus {
    PENDING,
    PROCESSING,
    SUCCESS,
    FAILED,
    CANCELLED
}
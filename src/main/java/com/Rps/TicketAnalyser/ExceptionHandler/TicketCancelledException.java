package com.Rps.TicketAnalyser.ExceptionHandler;

public class TicketCancelledException extends RuntimeException {
    public TicketCancelledException() {
        // No stack trace needed: this is expected control flow, not a bug.
        // (message, cause, enableSuppression, writableStackTrace)
        super("cancelled", null, false, false);
    }
}

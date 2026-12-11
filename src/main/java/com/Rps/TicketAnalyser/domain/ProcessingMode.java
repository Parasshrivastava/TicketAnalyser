package com.Rps.TicketAnalyser.domain;

public enum ProcessingMode {
    /** One ticket after another on the request thread. The baseline. */
    SEQUENTIAL,
    /** Classic: Callable tasks + ExecutorService.invokeAll() + Future.get(). */
    EXECUTOR,
    /** Modern: CompletableFuture.supplyAsync() + allOf() + join(). */
    COMPLETABLE_FUTURE
}

package com.Rps.TicketAnalyser.services;

import com.Rps.TicketAnalyser.ExceptionHandler.AnalysisFailedException;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;


@Component
public class LlmConcurrencyLimiter {

    private static final org.slf4j.Logger logger = LoggerFactory.getLogger(LlmConcurrencyLimiter.class);

    private final Semaphore permits;
    private final int maxConcurrent;
    private final long acquireTimeoutSeconds;

    // Statistics, updated by many threads at once, hence atomic.
    private final AtomicInteger inFlight = new AtomicInteger();        // calls running right now
    private final AtomicInteger maxObserved = new AtomicInteger();

    public LlmConcurrencyLimiter(
            @Value("${TicketAnalyser.concurrency.llm-max-concurrent:3}") int maxConcurrent,
            @Value("${TicketAnalyser.concurrency.llm-acquire-timeout-seconds:60}") long acquireTimeoutSeconds) {
        this.maxConcurrent = maxConcurrent;
        this.acquireTimeoutSeconds = acquireTimeoutSeconds;
        /*
         * fair = true: waiting threads get permits in arrival order (FIFO).
         * Unfair (the default) is slightly faster but can let a "lucky" thread
         * jump the queue repeatedly while another waits much longer.
         * For "first ticket in, first to the LLM", fairness is what we want.
         */
        this.permits = new Semaphore(maxConcurrent, true);

    }

    /**
     * Run the given LLM call, but only once a permit is available.
     *
     * Supplier<T> = "a piece of code that returns a T". The caller passes
     * a lambda, e.g. limiter.call(() -> analyzer.analyze(ticket)).
     * This keeps the limiter generic: it doesn't know what an analyzer is.
     */

      public <T> T call(Supplier<T> llmCall){
        boolean acquired=false;
        try {
            /*
             * tryAcquire with a timeout instead of acquire():
             * acquire() could wait FOREVER if something goes wrong.
             * Rule of thumb: never block without an upper limit.
             */
            acquired = permits.tryAcquire(acquireTimeoutSeconds, TimeUnit.SECONDS);
            if (!acquired) {
                throw new AnalysisFailedException(
                        "Timed out after " + acquireTimeoutSeconds + "s waiting for an LLM slot");
            }
            int now = inFlight.incrementAndGet();
            // Atomically: maxObserved = max(maxObserved, now). No lock needed.
            maxObserved.accumulateAndGet(now, Math::max);
            logger.debug("LLM slot acquired, in-flight={} [{}]", now, Thread.currentThread().getName());
            return llmCall.get();


        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // restore the flag (Day 1 rule)
            throw new AnalysisFailedException("Interrupted while waiting for an LLM slot", e);
        }
        finally {
            /*
             * THE most important line in this class.
             * release() is in finally so the permit goes back even if the LLM
             * call throws. Forget this and every exception "leaks" one permit.
             * After 3 failures nothing can ever call the LLM again: the app
             * hangs with no error at all.
             *
             * Only release if we actually acquired, otherwise we'd create
             * extra permits out of thin air (Semaphore doesn't check).
             */
            if (acquired) {
                inFlight.decrementAndGet();
                permits.release();
            }
        }
      }

    public int maxConcurrent() {
        return maxConcurrent;
    }

    public int maxObserved() {
        return maxObserved.get();
    }

    /** Reset the peak counter, e.g. before a measured batch run. */
    public void resetStats() {
        maxObserved.set(0);
    }

}

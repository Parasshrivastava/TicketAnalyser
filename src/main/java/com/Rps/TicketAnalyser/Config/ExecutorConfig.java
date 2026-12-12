package com.Rps.TicketAnalyser.Config;


import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class ExecutorConfig {

    private static final org.slf4j.Logger logger = LoggerFactory.getLogger(ExecutorConfig.class);

    @Bean(name = "ticketExecutor", destroyMethod = "shutdown")
    public ExecutorService ticketExecutor( @Value("${TicketAnalyser.concurrency.pool-size}")int poolSize
            , @Value("${TicketAnalyser.concurrency.queue-capacity}")int queueCapacity){

        ThreadPoolExecutor executor=new ThreadPoolExecutor(
                poolSize,                       // corePoolSize: threads kept alive even when idle
                poolSize,                       // maximumPoolSize: same as core = fixed-size pool
                60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new NamedThreadFactory("ticket-worker-"),
                new ThreadPoolExecutor.AbortPolicy()  // queue full -> throw RejectedExecutionException
        );

        logger.info("Ticket executor created: {} threads, queue capacity {}", poolSize, queueCapacity);
        return executor;

    }

    /**
     * Gives threads readable names (ticket-worker-1, ticket-worker-2, ...).
     * Default names like "pool-3-thread-7" make logs and thread dumps much
     * harder to read.
     */
    static final class NamedThreadFactory implements ThreadFactory {

        private final String prefix;
        // Several threads may be created at the same time, so the counter must be atomic.
        private final AtomicInteger counter = new AtomicInteger(1);

        NamedThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, prefix + counter.getAndIncrement());
            t.setDaemon(false); // non-daemon: JVM waits for it; shutdown() handles cleanup
            return t;
        }
    }
}

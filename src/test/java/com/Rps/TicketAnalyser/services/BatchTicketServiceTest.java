package com.Rps.TicketAnalyser.services;

import com.Rps.TicketAnalyser.Analyser.fakeTicketAnalyser;
import com.Rps.TicketAnalyser.Repository.BatchRegistry;
import com.Rps.TicketAnalyser.Repository.TicketResultStore;
import com.Rps.TicketAnalyser.domain.ProcessingMode;
import com.Rps.TicketAnalyser.domain.ProcessingStatus;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.model.BatchResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class BatchTicketServiceTest {

    private final ExecutorService executor = Executors.newFixedThreadPool(10);
    private final LlmConcurrencyLimiter limiter = new LlmConcurrencyLimiter(3, 10);
    private final BatchTicketService service = new BatchTicketService(
            new fakeTicketAnalyser(200l, 200l), limiter , executor, new TicketResultStore(), new BatchRegistry());

    private final List<Ticket> tickets = IntStream.range(0, 12)
            .mapToObj(i -> new Ticket("t" + i, "Refund not received " + i, "Still waiting for my refund"))
            .toList();

    @AfterEach
    void shutdown() {
        executor.shutdownNow();
    }

    @Test
    void sequentialProcessesAllTicketsOneByOne() {
        BatchResult r = service.process(tickets, ProcessingMode.SEQUENTIAL);

        assertThat(r.succeeded()).isEqualTo(12);
        assertThat(r.peakConcurrentLlm()).isEqualTo(1);       // never more than one at a time
        assertThat(r.wallClockMs()).isGreaterThanOrEqualTo(2400);
    }

    @Test
    void completableFutureIsFasterAndRespectsSemaphore() {
        BatchResult r = service.process(tickets, ProcessingMode.COMPLETABLE_FUTURE);

        assertThat(r.succeeded()).isEqualTo(12);
        assertThat(r.peakConcurrentLlm()).isLessThanOrEqualTo(3); // the semaphore holds
        assertThat(r.wallClockMs()).isLessThan(1500);             // ~800 ms, with slack for slow CI
    }

    @Test
    void executorModeKeepsResultsInInputOrder() {
        BatchResult r = service.process(tickets, ProcessingMode.EXECUTOR);

        assertThat(r.results()).extracting(res -> res.ticketId())
                .containsExactlyElementsOf(tickets.stream().map(Ticket::id).toList());
        assertThat(r.results()).allMatch(res -> res.status() == ProcessingStatus.SUCCESS);
    }
}

package com.Rps.TicketAnalyser.services;

import com.Rps.TicketAnalyser.Analyser.fakeTicketAnalyser;
import com.Rps.TicketAnalyser.Repository.BatchRegistry;
import com.Rps.TicketAnalyser.Repository.TicketResultStore;
import com.Rps.TicketAnalyser.domain.Batch;
import com.Rps.TicketAnalyser.domain.BatchStatus;
import com.Rps.TicketAnalyser.domain.ProcessingStatus;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.model.BatchSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class AsyncBatchTest {

    private final ExecutorService executor = Executors.newFixedThreadPool(10);
    private final BatchRegistry registry = new BatchRegistry();
    private final BatchTicketService service = new BatchTicketService(
            new fakeTicketAnalyser(200l, 200l), new LlmConcurrencyLimiter(3, 10)
            , executor,new TicketResultStore(), registry);

    @AfterEach
    void shutdown() {
        executor.shutdownNow();
    }

    private static List<Ticket> tickets(int n) {
        return IntStream.range(0, n)
                .mapToObj(i -> new Ticket("t" + i, "Refund not received " + i, "Still waiting"))
                .toList();
    }

    /** Poll like a client would, with an upper limit so a bug can't hang the test. */
    private static BatchSnapshot awaitFinished(Batch batch, Duration max) throws InterruptedException {
        long deadline = System.nanoTime() + max.toNanos();
        while (!batch.status().isFinished() && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        return batch.snapshot();
    }

    @Test
    void submitReturnsImmediatelyAndCompletesInBackground() throws Exception {
        long start = System.nanoTime();
        Batch batch = service.submitBatch(tickets(9));
        long submitMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(submitMs).isLessThan(100);                       // did NOT wait for ~600 ms of work
        assertThat(registry.find(batch.id())).isPresent();          // findable straight away

        BatchSnapshot done = awaitFinished(batch, Duration.ofSeconds(5));
        assertThat(done.status()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(done.completed()).isEqualTo(9);
        assertThat(done.succeeded()).isEqualTo(9);
        assertThat(done.progressPercent()).isEqualTo(100);
        assertThat(done.results()).allMatch(r -> r.status() == ProcessingStatus.SUCCESS);
    }

    @Test
    void progressIsVisibleWhileRunning() throws Exception {
        Batch batch = service.submitBatch(tickets(12));                  // ~4 rounds of 200 ms with 3 permits
        Thread.sleep(450);

        BatchSnapshot mid = batch.snapshot();
        assertThat(mid.status()).isEqualTo(BatchStatus.RUNNING);
        assertThat(mid.completed()).isBetween(1, 11);               // some done, not all

        assertThat(awaitFinished(batch, Duration.ofSeconds(5)).completed()).isEqualTo(12);
    }

    @Test
    void cancelSkipsTicketsThatHaveNotReachedTheLlm() throws Exception {
        Batch batch = service.submitBatch(tickets(30));                  // would take ~2 s
        Thread.sleep(300);                                          // let a few finish

        assertThat(batch.requestCancel()).isTrue();
        BatchSnapshot done = awaitFinished(batch, Duration.ofSeconds(5));

        assertThat(done.status()).isEqualTo(BatchStatus.CANCELLED);
        assertThat(done.cancelled()).isGreaterThan(0);
        assertThat(done.succeeded()).isGreaterThan(0);              // the early ones still count
        assertThat(done.succeeded() + done.failed() + done.cancelled()).isEqualTo(30);
        assertThat(batch.requestCancel()).isFalse();                // can't cancel twice
    }
}

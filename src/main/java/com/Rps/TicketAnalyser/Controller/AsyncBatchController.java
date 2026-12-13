package com.Rps.TicketAnalyser.Controller;


import com.Rps.TicketAnalyser.Repository.BatchRegistry;
import com.Rps.TicketAnalyser.Repository.TicketResultStore;
import com.Rps.TicketAnalyser.domain.Batch;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.model.BatchRequest;
import com.Rps.TicketAnalyser.model.BatchSnapshot;
import com.Rps.TicketAnalyser.services.BatchTicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tickets/batches")
public class AsyncBatchController {

    public final BatchTicketService batchTicketService;
    public final TicketResultStore ticketResultStore;
    public final BatchRegistry registry;

    public AsyncBatchController(BatchTicketService batchTicketService, TicketResultStore ticketResultStore, BatchRegistry registry) {
        this.batchTicketService = batchTicketService;
        this.ticketResultStore = ticketResultStore;
        this.registry = registry;
    }

    /** What POST returns: just enough to find the batch again. */
    public record BatchAccepted(String batchId, String status, int total, String statusUrl, String cancelUrl) {
    }

    @PostMapping()
    public ResponseEntity<BatchAccepted> submitBatch(@Valid BatchRequest request) {

        List<Ticket> tickets = request.tickets().stream().map(r ->
                new Ticket(UUID.randomUUID().toString(),
                        r.subject(), r.description())).toList();


        Batch batch=batchTicketService.submitBatch(tickets);
        String statusUrl = "/api/batches/" + batch.id();

        return ResponseEntity
                .accepted()                                // 202
                .location(URI.create(statusUrl))           // Location: /api/batches/{id}
                .body(new BatchAccepted(batch.id(), batch.status().name(), tickets.size(),
                        statusUrl, statusUrl + "/cancel"));

    }

    @GetMapping("/{batchId}")
    public ResponseEntity<BatchSnapshot> status(@PathVariable String batchId) {
        return registry.find(batchId)
                .map(b -> ResponseEntity.ok(b.snapshot()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{batchId}/cancel")
    public ResponseEntity<BatchSnapshot> cancel(@PathVariable String batchId) {
        return registry.find(batchId)
                .map(b -> b.requestCancel()
                        ? ResponseEntity.accepted().body(b.snapshot())                  // 202: will stop soon
                        : ResponseEntity.status(HttpStatus.CONFLICT).body(b.snapshot())) // 409: already done
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

}

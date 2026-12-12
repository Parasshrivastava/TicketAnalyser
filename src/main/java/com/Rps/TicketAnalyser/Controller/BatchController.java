package com.Rps.TicketAnalyser.Controller;


import com.Rps.TicketAnalyser.Repository.TicketResultStore;
import com.Rps.TicketAnalyser.domain.ProcessingMode;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.model.BatchRequest;
import com.Rps.TicketAnalyser.model.BatchResult;
import com.Rps.TicketAnalyser.model.TicketResult;
import com.Rps.TicketAnalyser.services.BatchTicketService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tickets")
public class BatchController {

    private final BatchTicketService batchTicketService;
    private final TicketResultStore ticketResultStore;

    public BatchController(BatchTicketService batchTicketService, TicketResultStore ticketResultStore) {
        this.batchTicketService = batchTicketService;
        this.ticketResultStore = ticketResultStore;
    }

    @PostMapping("/batch")
    public BatchResult processBatch(
            @Valid @RequestBody BatchRequest request,
            // Spring converts "EXECUTOR" in the URL to the enum value automatically.
            @RequestParam(defaultValue = "COMPLETABLE_FUTURE") ProcessingMode mode) {

        List<Ticket> tickets = request.tickets().stream()
                .map(r -> new Ticket(UUID.randomUUID().toString(), r.subject(), r.description()))
                .toList();

        return batchTicketService.process(tickets, mode);
    }

    @GetMapping("/results/{ticketId}")
    public ResponseEntity<TicketResult> getResult(@PathVariable String ticketId) {
        return ticketResultStore.find(ticketId)
                .map(ResponseEntity::ok)                      // 200 + body
                .orElseGet(() -> ResponseEntity.notFound().build()); // 404
    }

}

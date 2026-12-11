package com.Rps.TicketAnalyser.Controller;


import com.Rps.TicketAnalyser.Analyser.TicketAnalyser;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.domain.TicketAnalysis;
import com.Rps.TicketAnalyser.model.TicketAnalysisResponse;
import com.Rps.TicketAnalyser.model.TicketRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private static final Logger log = LoggerFactory.getLogger(TicketController.class);

    private final TicketAnalyser analyser;

    public TicketController(TicketAnalyser analyser) {
        this.analyser = analyser;
    }

    @PostMapping("/analyze")
    public TicketAnalysisResponse analyze(@Valid @RequestBody TicketRequest request) {
        // Map API request -> domain object, and give it an id.
          Ticket ticket = new Ticket(UUID.randomUUID().toString(), request.subject(), request.description());
        long start = System.nanoTime();
        TicketAnalysis analysis = analyser.analyze(ticket);
        long durationMs = (System.nanoTime() - start) / 1_000_000;
        log.info("Ticket {} -> {} / {} in {} ms using {} [thread={}]",
                ticket.id(), analysis.category(), analysis.priority(),
                durationMs, analyser.name(), Thread.currentThread().getName());

        return new TicketAnalysisResponse(ticket.id(), analysis, analyser.name(), durationMs);

    }

}

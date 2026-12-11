package com.Rps.TicketAnalyser.Analyser;

import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.domain.TicketAnalysis;

public interface TicketAnalyser {

    TicketAnalysis analyze(Ticket ticket);

    /** Short name for logs and API responses, e.g. "openai" or "fake". */
    String name();

}

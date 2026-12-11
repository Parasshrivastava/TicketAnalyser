package com.Rps.TicketAnalyser.model;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;


import java.util.List;

public record BatchRequest(
        @NotEmpty(message = "tickets list cannot be empty")
        @Size(max = 100, message = "tickets list must contain at most 100 tickets")
        List<TicketRequest> tickets
) {
}

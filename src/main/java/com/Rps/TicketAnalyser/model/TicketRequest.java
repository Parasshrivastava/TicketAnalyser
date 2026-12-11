package com.Rps.TicketAnalyser.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TicketRequest(

        @NotBlank(message = "subject is required")
        @Size(max = 200, message = "subject must be at most 200 characters")
        String subject,

        @NotBlank(message = "description is required")
        @Size(max = 4000, message = "description must be at most 4000 characters")
        String description
) {
}

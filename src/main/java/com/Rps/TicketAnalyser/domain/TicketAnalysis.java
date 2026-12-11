package com.Rps.TicketAnalyser.domain;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * What the LLM must give back for one ticket.
 *
 * Spring AI's .entity(TicketAnalysis.class):
 *   1. generates a JSON schema from this record (field names, types, enum values),
 *   2. appends "respond with JSON matching this schema" to our prompt,
 *   3. parses the model's JSON reply back into this record.
 *
 * @JsonPropertyDescription text is copied into that schema, so it acts as
 * extra instructions to the model for each field.
 *
 * NOTE: this record deliberately has NO ticket id. The model should only produce
 * what it can actually judge from the text. We attach the id ourselves.
 */
public record TicketAnalysis(

        @JsonPropertyDescription("The single best-matching category for the ticket")
        Category category,

        @JsonPropertyDescription("Urgency. CRITICAL only when the customer has lost money")
        Priority priority,

        @JsonPropertyDescription("One-sentence summary of the problem for a support agent, max 25 words")
        String summary,

        @JsonPropertyDescription("A short, polite first reply to the customer, 2-4 sentences, no promises about timelines")
        String suggestedReply
) {
}

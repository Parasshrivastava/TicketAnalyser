package com.Rps.TicketAnalyser.Analyser;

import com.Rps.TicketAnalyser.ExceptionHandler.AnalysisFailedException;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.domain.TicketAnalysis;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import tools.jackson.core.JacksonException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;


@Profile("!fake")
@Service
public class SpringAiTicketAnalyser implements TicketAnalyser {

    private static final Logger log = LoggerFactory.getLogger(SpringAiTicketAnalyser.class);

    public final ChatClient chatClient;

    public SpringAiTicketAnalyser(ChatClient.Builder builder) {
        this.chatClient = builder
                .defaultSystem(TicketPrompts.SYSTEM)   // sent with every request
                .build();
    }
    @Override
    public TicketAnalysis analyze(Ticket ticket) {
        log.debug("Sending ticket {} to LLM", ticket.id());
        TicketAnalysis analysis;
        try {
            analysis = chatClient.prompt()
                    // Native structured output: the JSON schema of TicketAnalysis is sent as
                    // Ollama's "format" option, so the model's decoding is constrained to it
                    // (instead of only asking for JSON in the prompt, which small models break).
                    .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)
                    .user(u -> u.text(TicketPrompts.USER)
                            .param("subject", ticket.subject())
                            .param("description", ticket.description()))
                    .call()
                    .entity(TicketAnalysis.class);
        } catch (JacksonException e) {
            // Model replied, but not with JSON we can map (truncated, wrong enum value...).
            throw new AnalysisFailedException("LLM returned unparseable output for ticket " + ticket.id(), e);
        }
        if (analysis == null || analysis.category() == null || analysis.priority() == null) {
            throw new AnalysisFailedException("LLM returned an incomplete analysis for ticket " + ticket.id());
        }
        return analysis;
    }

    public String name() {
        return "spring-ai-ollama";
    }
}

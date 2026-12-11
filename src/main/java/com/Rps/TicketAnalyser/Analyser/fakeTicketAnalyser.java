package com.Rps.TicketAnalyser.Analyser;

import com.Rps.TicketAnalyser.ExceptionHandler.AnalysisFailedException;
import com.Rps.TicketAnalyser.domain.Category;
import com.Rps.TicketAnalyser.domain.Priority;
import com.Rps.TicketAnalyser.domain.Ticket;
import com.Rps.TicketAnalyser.domain.TicketAnalysis;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;


@Profile("fake")
@Service
public class fakeTicketAnalyser implements TicketAnalyser {

    private static final org.slf4j.Logger log = LoggerFactory.getLogger(fakeTicketAnalyser.class);

    private final Long minDelayMs;

    private final Long maxDelayMs;

    public fakeTicketAnalyser( @Value("${TicketAnalyser.fake.min-delay-ms:1000}")Long minDelayMs,
                               @Value("${TicketAnalyser.fake.max-delay-ms:3000}") Long maxDelayMs) {
        this.minDelayMs = minDelayMs;
        this.maxDelayMs = maxDelayMs;
    }

    @Override
    public TicketAnalysis analyze(Ticket ticket) {
        simulateLatency(ticket);
        String text = (ticket.subject() + " " + ticket.description()).toLowerCase();

        // Very simple keyword rules. Order matters: the first match wins.
        if (containsAny(text, "deducted", "charged twice", "payment failed", "debited")) {
            return result(Category.PAYMENT, Priority.CRITICAL, ticket,
                    "Thank you for reporting this. We're sorry money was deducted without your order going through. "
                            + "Please share your transaction ID so we can trace the payment.");
        }
        if (containsAny(text, "refund")) {
            return result(Category.REFUND, Priority.MEDIUM, ticket,
                    "Thanks for reaching out about your refund. Could you share your order ID "
                            + "so we can check its current status?");
        }
        if (containsAny(text, "log in", "login", "password", "locked")) {
            return result(Category.LOGIN_ACCOUNT, Priority.HIGH, ticket,
                    "We're sorry you can't access your account. Please try resetting your password "
                            + "from the login page and let us know if the problem continues.");
        }
        if (containsAny(text, "crash", "error", "not loading", "bug", "freez")) {
            return result(Category.TECHNICAL_ISSUE, Priority.HIGH, ticket,
                    "Sorry about the trouble with the app. Could you tell us your device, OS version "
                            + "and app version so our team can reproduce the issue?");
        }
        if (containsAny(text, "change", "update") && containsAny(text, "email", "phone", "address")) {
            return result(Category.ACCOUNT_CHANGE, Priority.LOW, ticket,
                    "Happy to help you update your details. For security, please confirm the request "
                            + "from your registered email address.");
        }
        return result(Category.OTHER, Priority.LOW, ticket,
                "Thank you for contacting us. Could you share a few more details so we can help?");
    }


    private void simulateLatency(Ticket ticket) {
        long delay = ThreadLocalRandom.current().nextLong(minDelayMs, maxDelayMs + 1);
        log.debug("Fake LLM thinking for {} ms on ticket {} (thread {})",
                delay, ticket.id(), Thread.currentThread().getName());

        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AnalysisFailedException("Interrupted while analysing ticket " + ticket.id(), e);
        }
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String k : keywords) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private static TicketAnalysis result(Category c, Priority p, Ticket t, String reply) {
        String summary = "Customer reports: " + t.subject();
        return new TicketAnalysis(c, p, summary, reply);
    }

    @Override
    public String name() {
        return "fake";
    }
}

package com.Rps.TicketAnalyser.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Plain unit test: no Spring context, no network, runs in milliseconds.
 * We create the fake with 0 ms delay so the test is fast.
 */
class FakeTicketAnalyzerTest {

    private final FakeTicketAnalyzer analyzer = new FakeTicketAnalyzer(0, 0);

    @Test
    void paymentDeductedIsCritical() {
        TicketAnalysis a = analyzer.analyze(new Ticket("1",
                "Payment deducted but order not placed",
                "Rs 2,499 was deducted from my account but I got no order confirmation."));

        assertThat(a.category()).isEqualTo(Category.PAYMENT);
        assertThat(a.priority()).isEqualTo(Priority.CRITICAL);
    }

    @Test
    void loginProblemIsHigh() {
        TicketAnalysis a = analyzer.analyze(new Ticket("2",
                "Unable to log in", "It says invalid password even after reset."));

        assertThat(a.category()).isEqualTo(Category.LOGIN_ACCOUNT);
        assertThat(a.priority()).isEqualTo(Priority.HIGH);
    }

    @Test
    void emailChangeIsLow() {
        TicketAnalysis a = analyzer.analyze(new Ticket("5",
                "Change registered email", "I want to update my email to a new one."));

        assertThat(a.category()).isEqualTo(Category.ACCOUNT_CHANGE);
        assertThat(a.priority()).isEqualTo(Priority.LOW);
    }
}

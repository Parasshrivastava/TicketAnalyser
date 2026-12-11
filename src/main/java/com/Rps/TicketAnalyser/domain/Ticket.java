package com.Rps.TicketAnalyser.domain;
/**
 * A customer support ticket, as our service sees it internally.
 *
 * A Java record is an immutable data carrier: the compiler generates the
 * constructor, getters (id(), subject(), ...), equals/hashCode and toString.
 *
 * Immutability matters for this project: from Day 2 several threads will read
 * tickets at the same time. An object that can never change can be shared
 * between threads safely, with no locks at all.
 */
public record Ticket(
        String id,
        String subject,
        String description
) {
}

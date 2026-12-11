package com.Rps.TicketAnalyser.domain;

/**
 * How urgently support should act. Declared in increasing order of urgency,
 * so priority.compareTo(other) / ordinal() can be used for sorting later.
 */
public enum Priority {
    LOW,       // informational, cosmetic, simple profile changes
    MEDIUM,    // user blocked from one feature but has a workaround
    HIGH,      // user fully blocked (cannot log in, app keeps crashing)
    CRITICAL   // money involved and the customer is out of pocket
}


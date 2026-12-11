package com.Rps.TicketAnalyser.domain;

/**
 * What kind of problem the ticket is about.
 *
 * Why an enum and not a String?
 * - Spring AI puts the allowed values into the JSON schema it sends to the LLM,
 *   so the model is told "pick one of these exact values".
 * - If the model invents something else ("Billing"), conversion fails loudly
 *   instead of silently storing garbage.
 * - Later (Day 2+) we can switch on it, count by it, route by it.
 */
public enum Category {
    PAYMENT,          // money deducted, payment failed, double charge
    REFUND,           // refund not received, refund status
    LOGIN_ACCOUNT,    // cannot log in, password reset, locked account
    ACCOUNT_CHANGE,   // change email, phone, address, profile details
    TECHNICAL_ISSUE,  // app crash, bug, page not loading
    OTHER             // anything that doesn't fit
}
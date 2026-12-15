package com.niyamsaathi.orchestrator.question;

/**
 * The one question to ask now. issues.NextQuestion picks it.
 *
 * @param kind  "ask", or "confirm" to read an unconfirmed critical fact back
 * @param value the value to read back, or null when kind is "ask"
 */
public record Question(String field, String text, String kind, Object value) {
}

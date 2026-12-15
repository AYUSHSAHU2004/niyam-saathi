package com.niyamsaathi.orchestrator.profile;

import java.math.BigDecimal;

/**
 * A value that one source gives for a field.
 *
 * @param confidence    from 0 to 1, or null when no model was involved
 * @param evidenceQuote the exact words that state the value, or null
 */
public record Claim(Object value, FactSource source, BigDecimal confidence, String evidenceQuote) {

    public static Claim of(Object value, FactSource source) {
        return new Claim(value, source, null, null);
    }

    /** True if the user gave this value, in any way. */
    boolean isFromUser() {
        return source == FactSource.SPEECH || source == FactSource.USER_CONFIRMED;
    }
}

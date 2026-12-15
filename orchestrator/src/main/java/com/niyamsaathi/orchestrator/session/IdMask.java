package com.niyamsaathi.orchestrator.session;

import java.util.regex.Pattern;

/** Removes ID numbers from free text before it is stored (Hard rule 9). Phase 13 builds masking for documents. */
final class IdMask {

    private static final Pattern PAN = Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TWELVE_OR_MORE_DIGITS = Pattern.compile("\\b\\d(?:[ -]?\\d){11,}\\b"); // Aadhaar, FSSAI

    private IdMask() {
    }

    static String mask(String text) {
        return TWELVE_OR_MORE_DIGITS.matcher(PAN.matcher(text).replaceAll("[ID removed]")).replaceAll("[ID removed]");
    }
}

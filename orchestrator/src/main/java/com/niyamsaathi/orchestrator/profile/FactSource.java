package com.niyamsaathi.orchestrator.profile;

import com.fasterxml.jackson.annotation.JsonValue;

/** Where a value came from. SPEECH is anything the user said or typed that has not been confirmed yet. */
public enum FactSource {
    ORGANIZER, SPEECH, DOCUMENT, USER_CONFIRMED;

    @JsonValue
    public String code() {
        return name().toLowerCase();
    }

    public static FactSource of(String code) {
        return code == null ? null : valueOf(code.toUpperCase());
    }
}

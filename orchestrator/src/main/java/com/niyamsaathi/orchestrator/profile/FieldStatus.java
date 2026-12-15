package com.niyamsaathi.orchestrator.profile;

import com.fasterxml.jackson.annotation.JsonValue;

public enum FieldStatus {
    MISSING, PROVIDED, CONFLICTING, VERIFIED;

    @JsonValue
    public String code() {
        return name().toLowerCase();
    }

    public static FieldStatus of(String code) {
        return valueOf(code.toUpperCase());
    }
}

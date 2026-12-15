package com.niyamsaathi.orchestrator.question;

import com.fasterxml.jackson.annotation.JsonValue;

/** Language of the replies. HI is Devanagari, HINGLISH is Hindi in Roman script. */
public enum Language {
    HI, HINGLISH;

    @JsonValue
    public String code() {
        return name().toLowerCase();
    }
}

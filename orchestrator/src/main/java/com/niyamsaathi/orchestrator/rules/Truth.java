package com.niyamsaathi.orchestrator.rules;

/** A condition is UNKNOWN while a fact that could change it is missing or conflicting. */
public enum Truth {
    TRUE, FALSE, UNKNOWN;

    static Truth of(boolean value) {
        return value ? TRUE : FALSE;
    }
}

package com.niyamsaathi.orchestrator.issues;

import java.util.List;

/**
 * Something to settle before the case can go on.
 *
 * @param type          missing, conflict, ambiguous or not_met (the domain model)
 * @param check         the check that found it: missing, conflict, unclear, near_threshold or not_met
 * @param questionToAsk in the session's language. Null for not_met, which Phase 12 explains with a citation.
 */
public record Issue(String type, String check, List<String> fields, String questionToAsk) {

    /** True if the issue is about this field and can be settled by asking about it. */
    boolean asksAbout(String field) {
        return fields.equals(List.of(field)) && questionToAsk != null;
    }
}

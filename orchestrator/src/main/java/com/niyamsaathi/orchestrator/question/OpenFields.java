package com.niyamsaathi.orchestrator.question;

import java.util.List;
import java.util.Map;

import com.niyamsaathi.orchestrator.determination.Engine;
import com.niyamsaathi.orchestrator.rules.RuleBook;

/**
 * The facts that are still worth asking about, the most useful one first.
 *
 * <p>The rules engine finds them, so a question is asked only while a rule of the current step waits for its answer.
 * The steps follow rules.yaml: first whether the case belongs to this journey, then the pathway, then the documents
 * and conditions.
 */
public final class OpenFields {

    private OpenFields() {
    }

    public static List<String> ranked(RuleBook ruleBook, Map<String, Object> facts) {
        return Engine.determine(ruleBook, facts).openFields();
    }
}

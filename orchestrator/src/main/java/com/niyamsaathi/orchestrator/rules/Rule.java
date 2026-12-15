package com.niyamsaathi.orchestrator.rules;

import java.util.Map;
import java.util.Set;

/**
 * One rule from rules.yaml, with the parts that are needed so far.
 *
 * @param status  its status when the condition is TRUE
 * @param pathway only for pathway rules, otherwise null
 * @param metWhen only for condition rules, otherwise null
 */
public record Rule(String id, Type type, Condition condition, String status, String pathway, Condition metWhen) {

    public enum Type { ESCALATE, PATHWAY, DOCUMENT, CONDITION }

    public Truth evaluate(Map<String, Object> facts) {
        return condition.evaluate(facts);
    }

    /** The unknown facts that this rule still needs: to know if it applies, and then to know if it is met. */
    public Set<String> openFields(Map<String, Object> facts) {
        boolean canBeUnmet = metWhen != null && status.equals("APPLICABLE") && evaluate(facts) == Truth.TRUE;
        return canBeUnmet ? metWhen.openFields(facts) : condition.openFields(facts);
    }
}

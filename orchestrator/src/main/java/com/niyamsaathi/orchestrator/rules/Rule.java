package com.niyamsaathi.orchestrator.rules;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One rule from rules.yaml.
 *
 * @param status    its status when the condition is TRUE
 * @param pathway   only for pathway rules, otherwise null
 * @param metWhen   only for condition rules, otherwise null
 * @param citations at least one, checked by rules/test_rules.py
 * @param questionForAuthority only for a rule whose status is UNRESOLVED, otherwise null
 */
public record Rule(String id, Type type, String description, Condition condition, String status, String pathway,
                   Condition metWhen, List<Citation> citations, String questionForAuthority) {

    public enum Type { ESCALATE, PATHWAY, DOCUMENT, CONDITION }

    /** One passage of the official material, as written in rules.yaml. */
    public record Citation(String file, int page, String clause, String quote) {
    }

    public Truth evaluate(Map<String, Object> facts) {
        return condition.evaluate(facts);
    }

    /** The unknown facts that this rule still needs: to know if it applies, and then to know if it is met. */
    public Set<String> openFields(Map<String, Object> facts) {
        boolean canBeUnmet = metWhen != null && status.equals("APPLICABLE") && evaluate(facts) == Truth.TRUE;
        return canBeUnmet ? metWhen.openFields(facts) : condition.openFields(facts);
    }

    /** Every field that the rule looks at. */
    public Set<String> fields() {
        var fields = new LinkedHashSet<>(condition.fields());
        if (metWhen != null) {
            fields.addAll(metWhen.fields());
        }
        return fields;
    }
}

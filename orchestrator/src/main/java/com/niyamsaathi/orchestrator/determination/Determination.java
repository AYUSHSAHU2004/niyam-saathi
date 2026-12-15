package com.niyamsaathi.orchestrator.determination;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.niyamsaathi.orchestrator.rules.Rule;
import com.niyamsaathi.orchestrator.rules.Truth;

/**
 * What the rules say about one set of facts. Only the rules engine makes one (Hard rule 2).
 *
 * @param pathway      null while a fact is missing, the case is out of scope, or the sources leave it unclear
 * @param requirements every rule that was evaluated, in the order of rules.yaml
 * @param trace        every evaluation, with the facts that the rule looked at
 * @param facts        the facts that the rules used
 * @param openFields   facts worth asking about, the most useful first
 */
public record Determination(String pathway, List<Requirement> requirements, List<TraceEntry> trace,
                            Map<String, Object> facts, List<String> openFields) {

    /**
     * One rule and its status. Exactly one status for each rule (Hard rule 5).
     *
     * @param met        only for an APPLICABLE condition: is it met? Otherwise null.
     * @param waitingFor missing or conflicting facts that keep the rule open
     */
    public record Requirement(Rule rule, String status, Truth met, List<String> waitingFor) {

        /** UNRESOLVED although no fact is missing: the official material does not settle it. */
        public boolean isUnclear() {
            return status.equals("UNRESOLVED") && waitingFor.isEmpty();
        }
    }

    /** @param facts the fields the rule looked at, with null for a fact that is not known */
    public record TraceEntry(String ruleId, Truth result, Map<String, Object> facts) {
    }

    public Optional<Requirement> requirement(String ruleId) {
        return requirements.stream().filter(requirement -> requirement.rule().id().equals(ruleId)).findFirst();
    }

    /** True if the case is outside this journey, or a rule that applies is unclear. Phase 9 writes the escalation. */
    public boolean needsAuthority() {
        return requirements.stream().anyMatch(requirement -> requirement.isUnclear()
                || requirement.rule().type() == Rule.Type.ESCALATE && requirement.status().equals("APPLICABLE"));
    }
}

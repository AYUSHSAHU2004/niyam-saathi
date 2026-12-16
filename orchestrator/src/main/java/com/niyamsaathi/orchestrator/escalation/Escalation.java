package com.niyamsaathi.orchestrator.escalation;

import java.util.List;
import java.util.Map;

import com.niyamsaathi.orchestrator.rules.Rule;

/**
 * A question that only the authority (or a person helping the applicant) can settle. Hard rule 7: escalate, don't guess.
 *
 * @param reason               RULE_UNRESOLVED, STILL_OPEN_AFTER_TWO_ASKS, LOW_CONFIDENCE, OUT_OF_SCOPE or GUARANTEE_REQUESTED
 * @param subject              the rule or field it is about, or null for a guarantee request
 * @param facts                the facts that matter, with null for one that is not known
 * @param questionForAuthority in English, like the decision pack
 */
public record Escalation(String reason, String subject, Map<String, Object> facts, List<Rule.Citation> citations,
                         String questionForAuthority) {
}

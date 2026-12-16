package com.niyamsaathi.orchestrator.escalation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.determination.Determination.Requirement;
import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FieldStatus;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import com.niyamsaathi.orchestrator.rules.Field;
import com.niyamsaathi.orchestrator.rules.Rule;
import com.niyamsaathi.orchestrator.rules.RuleBook;

/**
 * The escalation triggers of Hard rule 7, except a guarantee request, which comes from what the user says (see
 * GuaranteeRequest).
 *
 * <ul>
 * <li>OUT_OF_SCOPE: an escalate rule applies, such as a railway premises or an existing licence</li>
 * <li>RULE_UNRESOLVED: a rule applies, but the official material does not settle it</li>
 * <li>STILL_OPEN_AFTER_TWO_ASKS: a conflict or an unclear answer is still open after two answers</li>
 * <li>LOW_CONFIDENCE: a value that extraction was not sure of is still not confirmed after two answers</li>
 * </ul>
 */
public final class Escalations {

    /** How many answers that do not settle an issue it takes to escalate it. */
    public static final int ASKS_BEFORE_ESCALATING = 2;

    private Escalations() {
    }

    /** @param asked for each field, how many answers left its conflict, unclear or low-confidence issue open */
    public static List<Escalation> current(RuleBook ruleBook, Profile profile, Determination determination,
                                           Map<String, Integer> asked, double minConfidence) {
        var escalations = new ArrayList<Escalation>();
        for (Requirement requirement : determination.requirements()) {
            Rule rule = requirement.rule();
            if (rule.type() == Rule.Type.ESCALATE && requirement.status().equals("APPLICABLE")) {
                escalations.add(new Escalation("OUT_OF_SCOPE", rule.id(), factsOf(rule, determination), rule.citations(),
                        Texts.outOfScope(rule)));
            } else if (requirement.isUnclear()) {
                escalations.add(new Escalation("RULE_UNRESOLVED", rule.id(), factsOf(rule, determination), rule.citations(),
                        rule.questionForAuthority() != null ? rule.questionForAuthority() : Texts.unclearRule(rule)));
            }
        }

        for (String name : determination.openFields()) {
            if (asked.getOrDefault(name, 0) < ASKS_BEFORE_ESCALATING) {
                continue;
            }
            Field field = ruleBook.field(name);
            ProfileField known = profile.field(name);
            var citations = citationsWaitingFor(name, determination);
            var unclear = profile.unclear().get(name);
            if (unclear != null) {
                escalations.add(new Escalation("STILL_OPEN_AFTER_TWO_ASKS", name, Map.of(name, Map.of("said", unclear.said())),
                        citations, Texts.stillUnclear(field, unclear.said())));
            } else if (known.status() == FieldStatus.CONFLICTING) {
                escalations.add(new Escalation("STILL_OPEN_AFTER_TWO_ASKS", name, Map.of(name, claims(field, known.claims())),
                        citations, Texts.stillConflicting(field, known.claims())));
            } else if (Profile.isUnsure(known, minConfidence)) {
                var claim = new Claim(known.value(), known.source(), known.confidence(), known.evidenceQuote());
                escalations.add(new Escalation("LOW_CONFIDENCE", name, Map.of(name, claims(field, List.of(claim))), citations,
                        Texts.lowConfidence(field, claim)));
            }
        }
        return escalations;
    }

    /** The values the rule looked at, and the pathway if there is one. */
    private static Map<String, Object> factsOf(Rule rule, Determination determination) {
        var facts = new LinkedHashMap<String, Object>();
        determination.trace().stream().filter(entry -> entry.ruleId().equals(rule.id())).findFirst()
                .ifPresent(entry -> facts.putAll(entry.facts()));
        if (determination.pathway() != null) {
            facts.put("pathway", determination.pathway());
        }
        return facts;
    }

    private static List<Map<String, Object>> claims(Field field, List<Claim> claims) {
        return claims.stream().map(claim -> {
            var described = new LinkedHashMap<String, Object>();
            described.put("value", claim.value());
            described.put("inWords", field.describe(claim.value(), "en"));
            described.put("source", claim.source().code());
            described.put("confidence", claim.confidence());
            return (Map<String, Object>) described;
        }).toList();
    }

    /** The citations of the rules that wait for this fact, so the authority sees why it matters. */
    private static List<Rule.Citation> citationsWaitingFor(String field, Determination determination) {
        var citations = new LinkedHashSet<Rule.Citation>();
        determination.requirements().stream().filter(requirement -> requirement.waitingFor().contains(field))
                .forEach(requirement -> citations.addAll(requirement.rule().citations()));
        return List.copyOf(citations);
    }

    /** For tests and texts: the claims as "Rs. 1,40,00,000 (speech)". */
    static String inWords(Field field, List<Claim> claims) {
        return claims.stream().map(claim -> "%s (%s)".formatted(field.describe(claim.value(), "en"), claim.source().code()))
                .collect(Collectors.joining(" and "));
    }
}

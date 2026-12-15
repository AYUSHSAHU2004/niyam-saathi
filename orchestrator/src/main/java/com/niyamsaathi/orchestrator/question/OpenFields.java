package com.niyamsaathi.orchestrator.question;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.niyamsaathi.orchestrator.rules.Rule;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import com.niyamsaathi.orchestrator.rules.Truth;

/**
 * Finds the fields that are still worth asking about, the most useful one first.
 *
 * <p>A field is worth asking about only while an undecided rule that can still matter depends on it. Fields are ranked by how
 * many of those rules depend on them. A tie follows the order of fields.yaml.
 *
 * <p>The steps follow rules.yaml, and each one waits for the one before it: first whether the case belongs to this journey,
 * then the pathway, then the documents and conditions.
 */
public final class OpenFields {

    private OpenFields() {
    }

    public static List<String> ranked(RuleBook ruleBook, Map<String, Object> facts) {
        var escalate = ruleBook.rules(Rule.Type.ESCALATE);
        if (escalate.stream().anyMatch(rule -> rule.evaluate(facts) == Truth.TRUE)) {
            return List.of(); // outside this journey, so no answer can help
        }
        var journeyFields = rank(ruleBook, escalate, facts);
        if (!journeyFields.isEmpty()) {
            return journeyFields;
        }

        Optional<String> pathway = highestPathway(ruleBook, facts);
        var pathwayRules = ruleBook.rules(Rule.Type.PATHWAY).stream()
                .filter(rule -> pathway.isEmpty() || isHigher(ruleBook, rule.pathway(), pathway.get())).toList();
        var pathwayFields = rank(ruleBook, pathwayRules, facts);
        if (!pathwayFields.isEmpty() || pathway.isEmpty()) {
            return pathwayFields;
        }

        var factsWithPathway = new HashMap<>(facts);
        factsWithPathway.put("pathway", pathway.get());
        var laterRules = new ArrayList<>(ruleBook.rules(Rule.Type.DOCUMENT));
        laterRules.addAll(ruleBook.rules(Rule.Type.CONDITION));
        return rank(ruleBook, laterRules, factsWithPathway);
    }

    /** The highest pathway that the known facts already support. A higher one may still be open. */
    private static Optional<String> highestPathway(RuleBook ruleBook, Map<String, Object> facts) {
        return ruleBook.pathwayOrder().stream()
                .filter(pathway -> ruleBook.rules(Rule.Type.PATHWAY).stream().anyMatch(rule -> rule.pathway().equals(pathway)
                        && rule.status().equals("APPLICABLE") && rule.evaluate(facts) == Truth.TRUE))
                .findFirst();
    }

    private static boolean isHigher(RuleBook ruleBook, String pathway, String other) {
        return ruleBook.pathwayOrder().indexOf(pathway) < ruleBook.pathwayOrder().indexOf(other);
    }

    private static List<String> rank(RuleBook ruleBook, List<Rule> rules, Map<String, Object> facts) {
        var dependants = new HashMap<String, Integer>();
        rules.forEach(rule -> rule.openFields(facts).forEach(field -> dependants.merge(field, 1, Integer::sum)));
        return ruleBook.fields().keySet().stream()
                .filter(dependants::containsKey)
                .sorted(Comparator.comparing(dependants::get, Comparator.reverseOrder()))
                .toList();
    }
}

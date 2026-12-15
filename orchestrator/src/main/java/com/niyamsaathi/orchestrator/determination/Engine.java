package com.niyamsaathi.orchestrator.determination;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.niyamsaathi.orchestrator.determination.Determination.Requirement;
import com.niyamsaathi.orchestrator.determination.Determination.TraceEntry;
import com.niyamsaathi.orchestrator.rules.Rule;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import com.niyamsaathi.orchestrator.rules.Truth;

/**
 * The rules engine. It follows "How rules are evaluated" at the top of rules.yaml, one step after the other:
 *
 * <ol>
 * <li>Escalate rules: does the case belong to this journey?</li>
 * <li>Pathway rules: the highest pathway that the facts support.</li>
 * <li>Document and condition rules, once there is a pathway.</li>
 * </ol>
 *
 * A step that cannot finish because a fact is missing stops the ones after it. Their rules then have no status.
 */
public final class Engine {

    private final RuleBook ruleBook;
    private final Map<String, Object> facts;
    private final Map<String, Requirement> requirements = new HashMap<>();
    private final List<TraceEntry> trace = new ArrayList<>();
    private final List<Rule> askable = new ArrayList<>();

    private Engine(RuleBook ruleBook, Map<String, Object> facts) {
        this.ruleBook = ruleBook;
        this.facts = Map.copyOf(facts);
    }

    /** @param facts only facts the user may rely on: see Profile.usableFacts */
    public static Determination determine(RuleBook ruleBook, Map<String, Object> facts) {
        return new Engine(ruleBook, facts).run();
    }

    private Determination run() {
        String pathway = belongsToJourney() ? pathway() : null;
        if (pathway != null) {
            documentsAndConditions(pathway);
        }
        var inOrder = ruleBook.rules().stream().map(rule -> requirements.get(rule.id())).filter(r -> r != null).toList();
        return new Determination(pathway, inOrder, List.copyOf(trace), facts, rankOpenFields());
    }

    /** Step 3 of rules.yaml. */
    private boolean belongsToJourney() {
        var rules = ruleBook.rules(Rule.Type.ESCALATE);
        var results = evaluate(rules, facts);
        if (results.containsValue(Truth.TRUE)) {
            rules.forEach(rule -> {
                switch (results.get(rule)) {
                    case TRUE -> set(rule, "APPLICABLE", List.of());
                    case FALSE -> set(rule, "INAPPLICABLE", List.of());
                    case UNKNOWN -> { } // the case is out of scope anyway
                }
            });
            return false;
        }
        rules.forEach(rule -> setFromResult(rule, results.get(rule), facts));
        if (results.containsValue(Truth.UNKNOWN)) {
            askable.addAll(rules);
            return false;
        }
        return true;
    }

    /** Step 4 of rules.yaml. Returns null if no pathway can be given yet. */
    private String pathway() {
        var rules = ruleBook.rules(Rule.Type.PATHWAY);
        var results = evaluate(rules, facts);
        var unclear = new ArrayList<Rule>();

        for (String level : ruleBook.pathwayOrder()) {
            var atLevel = rules.stream().filter(rule -> rule.pathway().equals(level)).toList();
            var supporting = atLevel.stream()
                    .filter(rule -> results.get(rule) == Truth.TRUE && rule.status().equals("APPLICABLE")).toList();
            if (!supporting.isEmpty()) {
                rules.forEach(rule -> set(rule, supporting.contains(rule) ? "APPLICABLE"
                        : unclear.contains(rule) ? "UNRESOLVED" : "INAPPLICABLE", List.of()));
                askable.addAll(rules.stream().filter(rule -> isHigher(rule.pathway(), level)).toList());
                return level;
            }
            var unknown = atLevel.stream().filter(rule -> results.get(rule) == Truth.UNKNOWN).toList();
            if (!unknown.isEmpty()) {
                // No pathway until these facts are known. Rules that already apply below wait for the same facts.
                var blocking = new LinkedHashSet<String>();
                unknown.forEach(rule -> blocking.addAll(rule.openFields(facts)));
                for (Rule rule : rules) {
                    switch (results.get(rule)) {
                        case FALSE -> set(rule, "INAPPLICABLE", List.of());
                        case UNKNOWN -> set(rule, "UNRESOLVED", List.copyOf(rule.openFields(facts)));
                        case TRUE -> set(rule, "UNRESOLVED", unclear.contains(rule) ? List.of() : List.copyOf(blocking));
                    }
                }
                // Worth asking: anything that could still lift the pathway above the best one that already applies
                var best = ruleBook.pathwayOrder().stream().filter(candidate -> rules.stream().anyMatch(rule ->
                        rule.pathway().equals(candidate) && results.get(rule) == Truth.TRUE
                                && rule.status().equals("APPLICABLE"))).findFirst();
                askable.addAll(rules.stream().filter(rule -> best.isEmpty() || isHigher(rule.pathway(), best.get())).toList());
                return null;
            }
            atLevel.stream().filter(rule -> results.get(rule) == Truth.TRUE).forEach(unclear::add);
        }
        rules.forEach(rule -> set(rule, unclear.contains(rule) ? "UNRESOLVED" : "INAPPLICABLE", List.of()));
        return null;
    }

    /** Step 5 of rules.yaml. */
    private void documentsAndConditions(String pathway) {
        var withPathway = new HashMap<>(facts);
        withPathway.put("pathway", pathway);
        var rules = new ArrayList<>(ruleBook.rules(Rule.Type.DOCUMENT));
        rules.addAll(ruleBook.rules(Rule.Type.CONDITION));
        var results = evaluate(rules, withPathway);
        rules.forEach(rule -> setFromResult(rule, results.get(rule), withPathway));
        askable.addAll(rules);
    }

    private void setFromResult(Rule rule, Truth result, Map<String, Object> facts) {
        switch (result) {
            case FALSE -> set(rule, "INAPPLICABLE", List.of());
            case UNKNOWN -> set(rule, "UNRESOLVED", List.copyOf(rule.openFields(facts)));
            case TRUE -> {
                boolean canBeUnmet = rule.metWhen() != null && rule.status().equals("APPLICABLE");
                if (canBeUnmet) {
                    Truth met = rule.metWhen().evaluate(facts);
                    trace.add(new TraceEntry(rule.id() + " (met)", met, valuesOf(rule.metWhen().fields(), facts)));
                    requirements.put(rule.id(), new Requirement(rule, rule.status(), met, List.copyOf(rule.openFields(facts))));
                } else {
                    set(rule, rule.status(), List.of());
                }
            }
        }
    }

    private void set(Rule rule, String status, List<String> waitingFor) {
        requirements.put(rule.id(), new Requirement(rule, status, null, waitingFor));
    }

    private Map<Rule, Truth> evaluate(List<Rule> rules, Map<String, Object> facts) {
        var results = new LinkedHashMap<Rule, Truth>();
        for (Rule rule : rules) {
            Truth result = rule.evaluate(facts);
            results.put(rule, result);
            trace.add(new TraceEntry(rule.id(), result, valuesOf(rule.condition().fields(), facts)));
        }
        return results;
    }

    private static Map<String, Object> valuesOf(Set<String> fields, Map<String, Object> facts) {
        var values = new LinkedHashMap<String, Object>();
        fields.forEach(field -> values.put(field, facts.get(field)));
        return values;
    }

    private boolean isHigher(String pathway, String other) {
        return ruleBook.pathwayOrder().indexOf(pathway) < ruleBook.pathwayOrder().indexOf(other);
    }

    /**
     * The facts that the rules of the current step still wait for. A fact that more of those rules depend on comes first,
     * and a tie follows the order of fields.yaml.
     */
    private List<String> rankOpenFields() {
        var factsNow = new HashMap<>(facts);
        requirements.values().stream().filter(r -> r.rule().type() == Rule.Type.PATHWAY && r.status().equals("APPLICABLE"))
                .findFirst().ifPresent(r -> factsNow.put("pathway", r.rule().pathway()));
        var dependants = new HashMap<String, Integer>();
        askable.forEach(rule -> rule.openFields(factsNow).forEach(field -> dependants.merge(field, 1, Integer::sum)));
        return ruleBook.fields().keySet().stream()
                .filter(dependants::containsKey)
                .sorted(Comparator.comparing(dependants::get, Comparator.reverseOrder()))
                .toList();
    }
}

package com.niyamsaathi.orchestrator.issues;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.question.Language;
import com.niyamsaathi.orchestrator.rules.Condition;
import com.niyamsaathi.orchestrator.rules.Rule;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import com.niyamsaathi.orchestrator.rules.Truth;

/**
 * The checks of Phase 8. Every issue comes with the question that settles it.
 *
 * <ul>
 * <li>missing: a fact that a rule of the current step needs</li>
 * <li>conflict: sources disagree about a needed fact, such as what the user said and what a document shows</li>
 * <li>unclear (ambiguous): a statement that could mean more than one value, such as an unclear business category</li>
 * <li>near_threshold (ambiguous): an unconfirmed number close to a limit in rules.yaml, so it is checked once more</li>
 * <li>low_confidence (ambiguous): an unconfirmed value that speech or document extraction was not sure of</li>
 * <li>not_met: an applicable condition that is not met</li>
 * </ul>
 */
public final class Issues {

    private Issues() {
    }

    public static List<Issue> current(RuleBook ruleBook, Profile profile, Determination determination, Language language,
                                      Checks checks) {
        var issues = new ArrayList<Issue>();
        profile.unclear().forEach((field, statement) -> issues.add(new Issue("ambiguous", "unclear", List.of(field),
                Texts.unclear(ruleBook.field(field), statement, language))));

        for (String name : determination.openFields()) {
            if (profile.unclear().containsKey(name)) {
                continue;
            }
            var field = ruleBook.field(name);
            var known = profile.field(name);
            switch (known.status()) {
                case MISSING -> issues.add(new Issue("missing", "missing", List.of(name), field.question().get(language.code())));
                case CONFLICTING -> issues.add(new Issue("conflict", "conflict", List.of(name),
                        Texts.conflict(field, known.claims(), language)));
                case PROVIDED -> {
                    if (Profile.isUnsure(known, checks.minConfidence())) {
                        issues.add(new Issue("ambiguous", "low_confidence", List.of(name), Texts.unsure(field, known.value(), language)));
                    } else {
                        nearestLimit(ruleBook, name, known.value(), checks.nearThresholdMargin()).ifPresent(limit -> issues.add(
                                new Issue("ambiguous", "near_threshold", List.of(name),
                                        Texts.nearThreshold(field, known.value(), limit, language))));
                    }
                }
                case VERIFIED -> { } // the rules use it, so it is never open
            }
        }

        determination.requirements().stream().filter(requirement -> requirement.met() == Truth.FALSE).forEach(requirement ->
                issues.add(new Issue("not_met", "not_met", List.copyOf(requirement.rule().metWhen().fields()), null)));
        return issues;
    }

    /** The limit in rules.yaml that this number is close to, if any. */
    static Optional<Long> nearestLimit(RuleBook ruleBook, String field, Object value, double margin) {
        if (!(value instanceof Long number)) {
            return Optional.empty();
        }
        return limits(ruleBook, field).stream()
                .filter(limit -> Math.abs(number - limit) <= margin * limit)
                .min((a, b) -> Long.compare(Math.abs(number - a), Math.abs(number - b)));
    }

    /** Every number that a rule compares this field with, such as the turnover limits. */
    static TreeSet<Long> limits(RuleBook ruleBook, String field) {
        var limits = new TreeSet<Long>();
        for (Rule rule : ruleBook.rules()) {
            collect(rule.condition(), field, limits);
        }
        return limits;
    }

    private static void collect(Condition condition, String field, TreeSet<Long> limits) {
        switch (condition) {
            case Condition.All all -> all.parts().forEach(part -> collect(part, field, limits));
            case Condition.Any any -> any.parts().forEach(part -> collect(part, field, limits));
            case Condition.Not not -> collect(not.part(), field, limits);
            case Condition.Comparison comparison -> {
                if (comparison.field().equals(field) && comparison.value() instanceof Long limit) {
                    limits.add(limit);
                }
            }
        }
    }
}

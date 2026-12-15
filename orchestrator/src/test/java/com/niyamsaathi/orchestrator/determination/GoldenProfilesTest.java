package com.niyamsaathi.orchestrator.determination;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static com.niyamsaathi.orchestrator.TestData.facts;
import static com.niyamsaathi.orchestrator.TestData.verifiedGoldenProfiles;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.determination.Determination.Requirement;
import com.niyamsaathi.orchestrator.rules.Rule;
import com.niyamsaathi.orchestrator.rules.Truth;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The Phase 7 bar: the engine gives the verified answer for every golden profile, and for its later change.
 * Checklists come in Phase 16, and the two-ask limit in Phase 9.
 */
class GoldenProfilesTest {

    record Case(String id, Map<String, Object> facts, JsonNode expected) {
    }

    static Stream<Named<Case>> cases() {
        return verifiedGoldenProfiles().stream().flatMap(golden -> {
            String id = golden.get("id").textValue();
            var first = Named.of(id, new Case(id, facts(golden), golden.get("expected")));
            if (!golden.has("change")) {
                return Stream.of(first);
            }
            var changed = facts(golden);
            String field = golden.at("/change/field").textValue();
            changed.put(field, RULES.read(field, golden.at("/change/value")));
            return Stream.of(first, Named.of(id + " after the change", new Case(id, changed, golden.at("/change/expected"))));
        });
    }

    @Test
    void everyVerifiedProfileIsTested() {
        assertThat(cases()).hasSizeGreaterThanOrEqualTo(22);
    }

    @ParameterizedTest
    @MethodSource("cases")
    void givesTheVerifiedPathway(Case golden) {
        var expected = golden.expected().get("pathway");

        assertThat(Engine.determine(RULES, golden.facts()).pathway()).isEqualTo(expected.isNull() ? null : expected.textValue());
    }

    /** A rule that the answer does not list is INAPPLICABLE, or has no status because its step has not run. */
    @ParameterizedTest
    @MethodSource("cases")
    void givesEveryRuleTheVerifiedStatus(Case golden) {
        var determination = Engine.determine(RULES, golden.facts());
        var listed = new HashMap<String, String>();
        golden.expected().get("requirements").properties()
                .forEach(status -> status.getValue().forEach(rule -> listed.put(rule.textValue(), status.getKey())));

        var actual = new HashMap<String, String>();
        determination.requirements().stream().filter(r -> !r.status().equals("INAPPLICABLE"))
                .forEach(r -> actual.put(r.rule().id(), r.status()));

        assertThat(actual).isEqualTo(listed);
    }

    @ParameterizedTest
    @MethodSource("cases")
    void findsTheConditionsThatAreNotMet(Case golden) {
        var notMet = new HashSet<String>();
        Engine.determine(RULES, golden.facts()).requirements().stream().filter(r -> r.met() == Truth.FALSE)
                .forEach(r -> notMet.addAll(r.rule().metWhen().fields()));

        assertThat(notMet).isEqualTo(issueFields(golden.expected(), Set.of("not_met")));
    }

    @ParameterizedTest
    @MethodSource("cases")
    void waitsForTheVerifiedOpenFacts(Case golden) {
        assertThat(Set.copyOf(Engine.determine(RULES, golden.facts()).openFields()))
                .isEqualTo(issueFields(golden.expected(), Set.of("missing", "conflict", "ambiguous")));
    }

    /** Escalations for an unclear rule or a case outside the journey. Phase 9 adds the two-ask limit. */
    @ParameterizedTest
    @MethodSource("cases")
    void findsWhatOnlyTheAuthorityCanSettle(Case golden) {
        var determination = Engine.determine(RULES, golden.facts());
        var found = new HashSet<String>();
        determination.requirements().stream()
                .filter(r -> r.isUnclear() || r.rule().type() == Rule.Type.ESCALATE && r.status().equals("APPLICABLE"))
                .map(Requirement::rule).map(Rule::id).forEach(found::add);

        var expected = new HashSet<String>();
        golden.expected().get("escalations").forEach(escalation -> {
            if (escalation.has("ruleId")) {
                expected.add(escalation.get("ruleId").textValue());
            }
        });
        assertThat(found).isEqualTo(expected);
        assertThat(determination.needsAuthority()).isEqualTo(!expected.isEmpty());
    }

    @ParameterizedTest
    @MethodSource("cases")
    void tracesEveryEvaluatedRuleWithTheFactsItUsed(Case golden) {
        var determination = Engine.determine(RULES, golden.facts());

        for (Requirement requirement : determination.requirements()) {
            var entry = determination.trace().stream().filter(t -> t.ruleId().equals(requirement.rule().id())).findFirst();
            assertThat(entry).as(requirement.rule().id()).isPresent();
            assertThat(entry.get().facts().keySet()).isEqualTo(requirement.rule().condition().fields());
        }
        assertThat(determination.requirements()).allMatch(r -> !r.rule().citations().isEmpty());
    }

    private static Set<String> issueFields(JsonNode expected, Set<String> types) {
        var fields = new HashSet<String>();
        expected.get("issues").forEach(issue -> {
            if (types.contains(issue.get("type").textValue())) {
                fields.add(issue.get("field").textValue());
            }
        });
        return fields;
    }
}

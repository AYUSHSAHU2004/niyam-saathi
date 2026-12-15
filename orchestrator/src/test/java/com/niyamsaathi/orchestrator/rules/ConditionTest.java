package com.niyamsaathi.orchestrator.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ConditionTest {

    private static final Condition IS_A = new Condition.Comparison("a", "eq", true);
    private static final Condition IS_B = new Condition.Comparison("b", "eq", true);
    private static final Condition IS_C = new Condition.Comparison("c", "eq", true);

    @Test
    void allIsFalseAsSoonAsOnePartIsFalse() {
        var all = new Condition.All(List.of(IS_A, IS_B));

        assertThat(all.evaluate(Map.of("a", false))).isEqualTo(Truth.FALSE);
        assertThat(all.evaluate(Map.of("a", true))).isEqualTo(Truth.UNKNOWN);
        assertThat(all.evaluate(Map.of("a", true, "b", true))).isEqualTo(Truth.TRUE);
    }

    @Test
    void anyIsTrueAsSoonAsOnePartIsTrue() {
        var any = new Condition.Any(List.of(IS_A, IS_B));

        assertThat(any.evaluate(Map.of("a", true))).isEqualTo(Truth.TRUE);
        assertThat(any.evaluate(Map.of("a", false))).isEqualTo(Truth.UNKNOWN);
        assertThat(any.evaluate(Map.of("a", false, "b", false))).isEqualTo(Truth.FALSE);
    }

    @Test
    void notKeepsUnknown() {
        var not = new Condition.Not(IS_A);

        assertThat(not.evaluate(Map.of("a", true))).isEqualTo(Truth.FALSE);
        assertThat(not.evaluate(Map.of("a", false))).isEqualTo(Truth.TRUE);
        assertThat(not.evaluate(Map.of())).isEqualTo(Truth.UNKNOWN);
    }

    @Test
    void openFieldsAreOnlyThoseThatCanStillChangeTheResult() {
        var condition = new Condition.All(List.of(IS_A, new Condition.Any(List.of(IS_B, IS_C))));

        assertThat(condition.openFields(Map.of())).containsExactlyInAnyOrder("a", "b", "c");
        assertThat(condition.openFields(Map.of("b", true))).containsExactly("a");
        assertThat(condition.openFields(Map.of("a", false))).isEmpty();
    }

    @Test
    void comparesNumbersTextAndLists() {
        Map<String, Object> facts = Map.of("number", 10L, "text", "x", "list", List.of("x", "y"));

        assertThat(compare("number", "gt", 10L, facts)).isEqualTo(Truth.FALSE);
        assertThat(compare("number", "lte", 10L, facts)).isEqualTo(Truth.TRUE);
        assertThat(compare("text", "in", List.of("x", "z"), facts)).isEqualTo(Truth.TRUE);
        assertThat(compare("list", "contains_any", List.of("y", "z"), facts)).isEqualTo(Truth.TRUE);
        assertThat(compare("list", "contains_only", List.of("y", "z"), facts)).isEqualTo(Truth.FALSE);
        assertThat(compare("list", "contains_only", List.of("x", "y", "z"), facts)).isEqualTo(Truth.TRUE);
    }

    private static Truth compare(String field, String op, Object value, Map<String, Object> facts) {
        return new Condition.Comparison(field, op, value).evaluate(facts);
    }
}

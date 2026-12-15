package com.niyamsaathi.orchestrator.determination;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static com.niyamsaathi.orchestrator.TestData.facts;
import static com.niyamsaathi.orchestrator.TestData.verifiedGoldenProfiles;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

class DiffTest {

    private static JsonNode golden(String number) {
        return verifiedGoldenProfiles().stream().filter(p -> p.get("id").textValue().startsWith(number + "-")).findFirst().orElseThrow();
    }

    private static Determination[] beforeAndAfterTheChange(JsonNode golden) {
        Map<String, Object> facts = facts(golden);
        var changed = new HashMap<>(facts);
        String field = golden.at("/change/field").textValue();
        changed.put(field, RULES.read(field, golden.at("/change/value")));
        return new Determination[] {Engine.determine(RULES, facts), Engine.determine(RULES, changed)};
    }

    /** Demo case (a). */
    @Test
    void saysWhichFactMovedThePathway() {
        var results = beforeAndAfterTheChange(golden("02"));

        String diff = Diff.describe(RULES, results[0], results[1]);

        assertThat(diff).startsWith("Pathway changed from Registration to State licence because annual_turnover changed "
                + "from Rs. 1,20,00,000 to Rs. 1,80,00,000.\nRequirements that changed:\n")
                .contains("- PATH-REGISTRATION-TURNOVER: APPLICABLE -> INAPPLICABLE",
                        "- PATH-STATE-TURNOVER: INAPPLICABLE -> APPLICABLE",
                        "- DOC-REG-PHOTO: APPLICABLE -> INAPPLICABLE",
                        "- DOC-LIC-DECLARATION: INAPPLICABLE -> APPLICABLE");
    }

    /** Demo case (c): the answer to the question gives the first pathway. */
    @Test
    void namesTheAnswerThatGaveAPathway() {
        var results = beforeAndAfterTheChange(golden("08"));

        assertThat(Diff.describe(RULES, results[0], results[1])).startsWith("Pathway changed from none to State licence because "
                + "activities changed from not known to Milling grains, cereals or pulses, such as a flour mill.");
    }

    @Test
    void saysWhenOnlyRequirementsChanged() {
        var facts = facts(golden("01"));
        var before = Engine.determine(RULES, facts);
        facts.put("has_insect_screens", false);

        assertThat(Diff.describe(RULES, before, Engine.determine(RULES, facts))).isEqualTo("""
                The pathway is still Registration, but some requirements changed because has_insect_screens changed from yes to no.
                Requirements that changed:
                - COND-REG-INSECT-SCREENS: APPLICABLE -> APPLICABLE, not met""");
    }

    @Test
    void saysNothingWhenNothingChanged() {
        var facts = facts(golden("01"));
        var before = Engine.determine(RULES, facts);
        facts.put("registered_street_vendor", false); // no rule depends on it for this business

        assertThat(Diff.same(before, Engine.determine(RULES, facts))).isTrue();
        assertThat(Diff.describe(RULES, before, Engine.determine(RULES, facts))).isNull();
    }
}

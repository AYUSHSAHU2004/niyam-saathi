package com.niyamsaathi.orchestrator.question;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static com.niyamsaathi.orchestrator.TestData.facts;
import static com.niyamsaathi.orchestrator.TestData.verifiedGoldenProfiles;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class OpenFieldsTest {

    private static final Map<String, Object> PATHWAY_FACTS = Map.of(
            "has_existing_fssai_licence", false, "activities", List.of("general_manufacturing"), "annual_turnover", 1_000_000L,
            "special_products", List.of("none"), "sells_on_own_platform", false, "premises_in_multiple_states", false,
            "supplies_other_states", false, "premises_location", "ordinary");

    static Stream<Named<JsonNode>> golden() {
        return verifiedGoldenProfiles().stream().map(profile -> Named.of(profile.get("id").textValue(), profile));
    }

    /** A new business in an ordinary place, so the case belongs to this journey. */
    private static List<String> openAfter(String activity) {
        return OpenFields.ranked(RULES, Map.of("has_existing_fssai_licence", false, "premises_location", "ordinary",
                "activities", List.of(activity)));
    }

    @Test
    void asksFirstIfTheCaseBelongsToThisJourney() {
        assertThat(OpenFields.ranked(RULES, Map.of())).containsExactly("activities", "has_existing_fssai_licence",
                "premises_location", "registered_street_vendor");
        assertThat(OpenFields.ranked(RULES, Map.of("activities", List.of("retail"))))
                .containsExactly("has_existing_fssai_licence", "premises_location");
    }

    @Test
    void thenAsksForTheFactThatMostPathwayRulesDependOn() {
        assertThat(openAfter("general_manufacturing")).containsExactly("annual_turnover", "premises_in_multiple_states",
                "special_products", "sells_on_own_platform", "supplies_other_states");
    }

    @Test
    void skipsQuestionsThatCannotMatterForTheActivity() {
        assertThat(openAfter("retail"))
                .doesNotContain("special_products", "registered_street_vendor", "manufacturers_in_multiple_states");
        assertThat(openAfter("hawker")).containsExactly("registered_street_vendor");
        assertThat(openAfter("relabelling")).contains("manufacturers_in_multiple_states");
    }

    @Test
    void stopsAskingAboutThePathwayOnceTheHighestOneApplies() {
        assertThat(openAfter("general_manufacturing")).contains("annual_turnover");
        assertThat(openAfter("import")).contains("legal_form").doesNotContain("annual_turnover", "sells_on_own_platform");
    }

    @Test
    void asksNothingOnceTheCaseIsOutsideTheJourney() {
        assertThat(OpenFields.ranked(RULES, Map.of("premises_location", "railway_station"))).isEmpty();
        assertThat(OpenFields.ranked(RULES, Map.of("has_existing_fssai_licence", true))).isEmpty();
    }

    @Test
    void asksAboutDocumentsOnlyAfterThePathwayIsSettled() {
        var withoutTurnover = new HashMap<>(PATHWAY_FACTS);
        withoutTurnover.remove("annual_turnover");

        assertThat(OpenFields.ranked(RULES, withoutTurnover)).containsExactly("annual_turnover");
        assertThat(OpenFields.ranked(RULES, PATHWAY_FACTS)).containsExactlyInAnyOrder("premises_address_matches_id", "has_pan",
                "has_potable_water", "has_insect_screens", "has_waste_disposal");
    }

    @Test
    void licenceNeedsOtherDocumentFactsThanRegistration() {
        var licence = new HashMap<>(PATHWAY_FACTS);
        licence.put("annual_turnover", 20_000_000L);

        assertThat(OpenFields.ranked(RULES, licence)).contains("legal_form", "water_source").doesNotContain("has_pan");
    }

    /** The verified answers list every fact that is still open. The picker must find exactly those. */
    @ParameterizedTest
    @MethodSource("golden")
    void findsTheOpenFactsOfEveryGoldenProfile(JsonNode golden) {
        var facts = facts(golden);
        assertThat(Set.copyOf(OpenFields.ranked(RULES, facts))).isEqualTo(openIn(golden.get("expected")));

        if (golden.has("change")) {
            String field = golden.at("/change/field").textValue();
            facts.put(field, RULES.read(field, golden.at("/change/value")));
            assertThat(Set.copyOf(OpenFields.ranked(RULES, facts))).isEqualTo(openIn(golden.at("/change/expected")));
        }
    }

    /** Starts with an empty profile and answers one question at a time, until nothing is open or there is no answer. */
    @ParameterizedTest
    @MethodSource("golden")
    void askingOneByOneReachesTheSameOpenFacts(JsonNode golden) {
        var answers = facts(golden);
        var known = new HashMap<String, Object>();
        var asked = new ArrayList<String>();

        for (var open = OpenFields.ranked(RULES, known); !open.isEmpty(); open = OpenFields.ranked(RULES, known)) {
            var answerable = open.stream().filter(answers::containsKey).findFirst();
            if (answerable.isEmpty()) {
                assertThat(Set.copyOf(open)).isEqualTo(openIn(golden.get("expected")));
                return;
            }
            asked.add(answerable.get());
            known.put(answerable.get(), answers.get(answerable.get()));
        }

        assertThat(asked).doesNotHaveDuplicates();
        assertThat(openIn(golden.get("expected"))).isEmpty();
    }

    private static Set<String> openIn(JsonNode expected) {
        var fields = new HashSet<String>();
        for (JsonNode issue : expected.get("issues")) {
            if (!issue.get("type").textValue().equals("not_met")) {
                fields.add(issue.get("field").textValue());
            }
        }
        return fields;
    }
}

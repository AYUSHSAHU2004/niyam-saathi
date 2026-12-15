package com.niyamsaathi.orchestrator.determination;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.niyamsaathi.orchestrator.rules.Truth;
import org.junit.jupiter.api.Test;

/** Each evaluation step of rules.yaml, on small made-up profiles. GoldenProfilesTest covers whole businesses. */
class EngineTest {

    private static final Map<String, Object> SNACK_MAKER = Map.of(
            "has_existing_fssai_licence", false, "activities", List.of("general_manufacturing"), "annual_turnover", 1_000_000L,
            "special_products", List.of("none"), "sells_on_own_platform", false, "premises_in_multiple_states", false,
            "supplies_other_states", false, "premises_location", "ordinary");

    private static Determination determine(Map<String, Object> changes) {
        var facts = new HashMap<>(SNACK_MAKER);
        facts.putAll(changes);
        facts.values().removeIf(value -> value.equals("unknown"));
        return Engine.determine(RULES, facts);
    }

    private static String status(Determination determination, String ruleId) {
        return determination.requirement(ruleId).map(Determination.Requirement::status).orElse("no status");
    }

    @Test
    void sameFactsAlwaysGiveTheSameResult() {
        assertThat(determine(Map.of())).isEqualTo(determine(Map.of()));
    }

    @Test
    void caseOutsideTheJourneyStopsBeforeThePathway() {
        var determination = determine(Map.of("premises_location", "railway_station"));

        assertThat(determination.pathway()).isNull();
        assertThat(status(determination, "ESC-SPECIAL-PREMISES")).isEqualTo("APPLICABLE");
        assertThat(status(determination, "PATH-REGISTRATION-TURNOVER")).isEqualTo("no status");
        assertThat(determination.needsAuthority()).isTrue();
    }

    @Test
    void missingFactForTheJourneyStepStopsEverythingAfterIt() {
        var determination = determine(Map.of("has_existing_fssai_licence", "unknown"));

        assertThat(determination.pathway()).isNull();
        assertThat(status(determination, "ESC-EXISTING-LICENCE")).isEqualTo("UNRESOLVED");
        assertThat(status(determination, "PATH-REGISTRATION-TURNOVER")).isEqualTo("no status");
        assertThat(determination.openFields()).containsExactly("has_existing_fssai_licence");
        assertThat(determination.needsAuthority()).isFalse();
    }

    @Test
    void highestPathwayWinsAndTheOthersDoNotApply() {
        var determination = determine(Map.of("activities", List.of("general_manufacturing", "grain_milling")));

        assertThat(determination.pathway()).isEqualTo("STATE_LICENCE");
        assertThat(status(determination, "PATH-STATE-GRAIN-MILLING")).isEqualTo("APPLICABLE");
        assertThat(status(determination, "PATH-REGISTRATION-TURNOVER")).isEqualTo("INAPPLICABLE");
    }

    @Test
    void missingFactForAHigherPathwayHoldsBackTheLowerOne() {
        var determination = determine(Map.of("activities", List.of("grain_milling"), "sells_on_own_platform", "unknown"));

        assertThat(determination.pathway()).isNull();
        assertThat(status(determination, "PATH-CENTRAL-OWN-PLATFORM")).isEqualTo("UNRESOLVED");
        var milling = determination.requirement("PATH-STATE-GRAIN-MILLING").orElseThrow();
        assertThat(milling.status()).isEqualTo("UNRESOLVED");
        assertThat(milling.waitingFor()).containsExactly("sells_on_own_platform");
        assertThat(milling.isUnclear()).isFalse();
        assertThat(determination.openFields()).containsExactly("sells_on_own_platform");
    }

    @Test
    void unclearHigherRuleStaysOpenNextToThePathwayTheFactsSupport() {
        var determination = determine(Map.of("supplies_other_states", true));

        assertThat(determination.pathway()).isEqualTo("REGISTRATION");
        assertThat(determination.requirement("PATH-UNCLEAR-INTERSTATE-SUPPLY").orElseThrow().isUnclear()).isTrue();
        assertThat(determination.needsAuthority()).isTrue();
    }

    @Test
    void onlyAnUnclearRuleAppliesSoThereIsNoPathway() {
        var determination = determine(Map.of("activities", List.of("canteen"), "annual_turnover", 500_000_001L));

        assertThat(determination.pathway()).isNull();
        assertThat(determination.requirement("PATH-UNCLEAR-LARGE-CANTEEN").orElseThrow().isUnclear()).isTrue();
        assertThat(determination.openFields()).isEmpty();
    }

    @Test
    void documentRulesUseThePathway() {
        var registration = determine(Map.of());
        var licence = determine(Map.of("annual_turnover", 20_000_000L));

        assertThat(status(registration, "DOC-REG-PHOTO")).isEqualTo("APPLICABLE");
        assertThat(status(registration, "DOC-LIC-DECLARATION")).isEqualTo("INAPPLICABLE");
        assertThat(status(licence, "DOC-LIC-DECLARATION")).isEqualTo("APPLICABLE");
        assertThat(status(licence, "DOC-LIC-OTHER")).isEqualTo("CONDITIONAL");
    }

    @Test
    void applicableConditionIsMetNotMetOrNotKnownYet() {
        var screens = "COND-REG-INSECT-SCREENS";

        assertThat(determine(Map.of("has_insect_screens", true)).requirement(screens).orElseThrow().met()).isEqualTo(Truth.TRUE);
        assertThat(determine(Map.of("has_insect_screens", false)).requirement(screens).orElseThrow().met()).isEqualTo(Truth.FALSE);
        var unknown = determine(Map.of()).requirement(screens).orElseThrow();
        assertThat(unknown.met()).isEqualTo(Truth.UNKNOWN);
        assertThat(unknown.waitingFor()).containsExactly("has_insect_screens");
    }

    @Test
    void conditionalRuleNeverAsksWhetherItIsMet() {
        var determination = determine(Map.of("annual_turnover", 20_000_000L, "activities", List.of("catering")));
        var technicalPerson = determination.requirement("COND-LIC-TECHNICAL-PERSON-OTHER").orElseThrow();

        assertThat(technicalPerson.status()).isEqualTo("CONDITIONAL");
        assertThat(technicalPerson.met()).isNull();
        assertThat(determination.openFields()).doesNotContain("has_technical_person");
    }
}

package com.niyamsaathi.orchestrator.escalation;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static com.niyamsaathi.orchestrator.TestData.verifiedGoldenProfiles;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.determination.Engine;
import com.niyamsaathi.orchestrator.issues.IssuesTest;
import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** One test group for each trigger of Hard rule 7. GuaranteeRequestTest covers the guarantee request. */
class EscalationsTest {

    private static final double MIN_CONFIDENCE = 0.6;
    private static final List<String> FORBIDDEN = List.of("approved", "you are compliant", "guaranteed");

    /** A snack maker with every pathway fact confirmed, so one change decides what happens. */
    private static Profile snackMaker(Map<String, Object> changes) {
        var facts = new HashMap<String, Object>(Map.of("has_existing_fssai_licence", false, "premises_location", "ordinary",
                "activities", List.of("general_manufacturing"), "annual_turnover", 1_000_000L, "special_products", List.of("none"),
                "sells_on_own_platform", false, "premises_in_multiple_states", false, "supplies_other_states", false));
        facts.putAll(changes);
        var fields = new HashMap<String, ProfileField>();
        facts.forEach((name, value) -> fields.put(name, ProfileField.MISSING.accept(Claim.of(value, FactSource.USER_CONFIRMED))));
        return Profile.of(RULES, fields);
    }

    private static List<Escalation> escalations(Profile profile, Map<String, Integer> asked) {
        Determination determination = Engine.determine(RULES, profile.usableFacts(RULES, MIN_CONFIDENCE));
        return Escalations.current(RULES, profile, determination, asked, MIN_CONFIDENCE);
    }

    private static Escalation only(List<Escalation> escalations) {
        assertThat(escalations).hasSize(1);
        Escalation escalation = escalations.getFirst();
        assertThat(escalation.questionForAuthority()).isNotBlank();
        FORBIDDEN.forEach(phrase -> assertThat(escalation.questionForAuthority().toLowerCase()).doesNotContain(phrase));
        return escalation;
    }

    @Test
    void nothingToEscalateForAClearCase() {
        assertThat(escalations(snackMaker(Map.of()), Map.of())).isEmpty();
    }

    // --- OUT_OF_SCOPE ---

    @Test
    void caseOutsideTheJourneyIsEscalatedWithTheRuleAndItsSources() {
        var escalation = only(escalations(snackMaker(Map.of("premises_location", "railway_station")), Map.of()));

        assertThat(escalation.reason()).isEqualTo("OUT_OF_SCOPE");
        assertThat(escalation.subject()).isEqualTo("ESC-SPECIAL-PREMISES");
        assertThat(escalation.facts()).containsEntry("premises_location", "railway_station");
        assertThat(escalation.citations()).isEqualTo(RULES.rule("ESC-SPECIAL-PREMISES").citations()).isNotEmpty();
        assertThat(escalation.questionForAuthority()).startsWith("This food business is outside the new-application journey");
    }

    // --- RULE_UNRESOLVED ---

    @Test
    void unclearRuleIsEscalatedWithItsOwnQuestionAndThePathwayThatStands() {
        var escalation = only(escalations(snackMaker(Map.of("supplies_other_states", true)), Map.of()));

        assertThat(escalation.reason()).isEqualTo("RULE_UNRESOLVED");
        assertThat(escalation.subject()).isEqualTo("PATH-UNCLEAR-INTERSTATE-SUPPLY");
        assertThat(escalation.questionForAuthority()).isEqualTo(RULES.rule("PATH-UNCLEAR-INTERSTATE-SUPPLY").questionForAuthority());
        assertThat(escalation.facts()).containsEntry("supplies_other_states", true).containsEntry("pathway", "REGISTRATION");
        assertThat(escalation.citations()).isNotEmpty();
    }

    // --- STILL_OPEN_AFTER_TWO_ASKS ---

    @Test
    void conflictIsEscalatedOnlyAfterTwoAnswersLeaveItOpen() {
        var conflict = ProfileField.MISSING.accept(Claim.of(14_000_000L, FactSource.SPEECH))
                .accept(Claim.of(17_000_000L, FactSource.DOCUMENT));
        var profile = snackMaker(Map.of()).with("annual_turnover", conflict);

        assertThat(escalations(profile, Map.of("annual_turnover", 1))).isEmpty();
        var escalation = only(escalations(profile, Map.of("annual_turnover", 2)));
        assertThat(escalation.reason()).isEqualTo("STILL_OPEN_AFTER_TWO_ASKS");
        assertThat(escalation.subject()).isEqualTo("annual_turnover");
        assertThat(escalation.questionForAuthority()).contains("Rs. 1,40,00,000 (speech) and Rs. 1,70,00,000 (document)");
        assertThat(escalation.citations()).containsAll(RULES.rule("PATH-STATE-TURNOVER").citations());
    }

    @Test
    void unclearAnswerIsEscalatedAfterTwoAnswersToo() {
        var profile = snackMaker(Map.of()).with("activities", ProfileField.MISSING)
                .withUnclear("activities", new Profile.Unclear("Main aate ka kaam karta hoon", List.of(), FactSource.SPEECH));

        var escalation = only(escalations(profile, Map.of("activities", 2)));
        assertThat(escalation.reason()).isEqualTo("STILL_OPEN_AFTER_TWO_ASKS");
        assertThat(escalation.questionForAuthority()).contains("They said: \"Main aate ka kaam karta hoon\"");
    }

    // --- LOW_CONFIDENCE ---

    @Test
    void valueReadWithLowConfidenceDoesNotCountAndIsEscalatedAfterTwoAnswers() {
        var unsure = ProfileField.MISSING.accept(new Claim(true, FactSource.SPEECH, new BigDecimal("0.40"), "paani hai"));
        var profile = snackMaker(Map.of()).with("has_potable_water", unsure);

        assertThat(profile.usableFacts(RULES, MIN_CONFIDENCE)).doesNotContainKey("has_potable_water");
        assertThat(escalations(profile, Map.of("has_potable_water", 1))).isEmpty();
        var escalation = only(escalations(profile, Map.of("has_potable_water", 2)));
        assertThat(escalation.reason()).isEqualTo("LOW_CONFIDENCE");
        assertThat(escalation.questionForAuthority()).contains("read as yes from speech, with confidence 0.4");
    }

    @Test
    void confidentOrConfirmedValueIsNeverLowConfidence() {
        var sure = ProfileField.MISSING.accept(new Claim(true, FactSource.SPEECH, new BigDecimal("0.95"), null));
        var confirmed = ProfileField.MISSING.accept(new Claim(true, FactSource.SPEECH, new BigDecimal("0.40"), null))
                .accept(Claim.of(true, FactSource.USER_CONFIRMED));

        assertThat(snackMaker(Map.of()).with("has_potable_water", sure).usableFacts(RULES, MIN_CONFIDENCE))
                .containsEntry("has_potable_water", true);
        assertThat(snackMaker(Map.of()).with("has_potable_water", confirmed).usableFacts(RULES, MIN_CONFIDENCE))
                .containsEntry("has_potable_water", true);
    }

    // --- GUARANTEE_REQUESTED ---

    @Test
    void guaranteeRequestIsEscalatedWithTheWordsAndNeverPromised() {
        var determination = Engine.determine(RULES, snackMaker(Map.of()).usableFacts(RULES));

        var escalation = GuaranteeRequest.escalation("Pakka approve ho jayega na?", determination);
        assertThat(only(List.of(escalation)).reason()).isEqualTo("GUARANTEE_REQUESTED");
        assertThat(escalation.subject()).isNull();
        assertThat(escalation.facts()).containsEntry("said", "Pakka approve ho jayega na?");
        assertThat(escalation.questionForAuthority()).contains("cannot promise approval");
    }

    // --- golden profiles ---

    static Stream<Named<JsonNode>> golden() {
        return verifiedGoldenProfiles().stream().map(profile -> Named.of(profile.get("id").textValue(), profile));
    }

    @ParameterizedTest
    @MethodSource("golden")
    void findsTheVerifiedEscalationsOfEveryGoldenProfile(JsonNode golden) {
        var asked = new HashMap<String, Integer>();
        golden.get("openIssues").forEach(open -> asked.put(open.get("field").textValue(), open.get("timesAsked").intValue()));

        var found = new HashSet<String>();
        escalations(IssuesTest.profileOf(golden), asked).forEach(escalation -> found.add(escalation.reason() + " " + escalation.subject()));

        var expected = new HashSet<String>();
        golden.at("/expected/escalations").forEach(escalation -> expected.add(escalation.get("reason").textValue() + " "
                + (escalation.has("ruleId") ? escalation.get("ruleId") : escalation.get("field")).textValue()));
        assertThat(found).isEqualTo(expected);
    }
}

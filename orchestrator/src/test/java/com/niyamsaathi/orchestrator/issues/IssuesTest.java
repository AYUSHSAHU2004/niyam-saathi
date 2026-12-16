package com.niyamsaathi.orchestrator.issues;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static com.niyamsaathi.orchestrator.TestData.facts;
import static com.niyamsaathi.orchestrator.TestData.verifiedGoldenProfiles;
import static com.niyamsaathi.orchestrator.issues.NextQuestionTest.SHOP;
import static com.niyamsaathi.orchestrator.issues.NextQuestionTest.confirmed;
import static com.niyamsaathi.orchestrator.issues.NextQuestionTest.next;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.determination.Engine;
import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import com.niyamsaathi.orchestrator.question.Language;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/** One test group for each issue type, then the golden profiles. */
public class IssuesTest {

    private static List<Issue> issues(Profile profile, Language language) {
        var determination = Engine.determine(RULES, profile.usableFacts(RULES));
        return Issues.current(RULES, profile, determination, language, Checks.DEFAULT);
    }

    private static ProfileField says(FactSource source, Object value) {
        return ProfileField.MISSING.accept(Claim.of(value, source));
    }

    private static Issue only(List<Issue> issues, String check) {
        var found = issues.stream().filter(issue -> issue.check().equals(check)).toList();
        assertThat(found).hasSize(1);
        return found.getFirst();
    }

    // --- missing ---

    @Test
    void everyMissingFactIsAskedWithItsOwnQuestion() {
        var missing = issues(SHOP, Language.HINGLISH).stream().filter(issue -> issue.check().equals("missing")).toList();

        assertThat(missing).extracting(Issue::fields).containsExactlyInAnyOrder(List.of("annual_turnover"),
                List.of("premises_in_multiple_states"), List.of("sells_on_own_platform"), List.of("supplies_other_states"));
        assertThat(missing).allMatch(issue -> issue.type().equals("missing")
                && issue.questionToAsk().equals(RULES.field(issue.fields().getFirst()).question().get("hinglish")));
    }

    // --- conflict: spoken and document values disagree ---

    @Test
    void spokenAndDocumentValuesThatDisagreeAreAConflict() {
        var conflict = says(FactSource.SPEECH, 14_000_000L).accept(Claim.of(17_000_000L, FactSource.DOCUMENT));
        var profile = SHOP.with("annual_turnover", conflict);

        var issue = only(issues(profile, Language.HINGLISH), "conflict");
        assertThat(issue.type()).isEqualTo("conflict");
        assertThat(issue.questionToAsk()).endsWith("Humein alag-alag jaankari mili hai. "
                + "Aapne bataya: Rs. 1,40,00,000; document mein hai: Rs. 1,70,00,000. Inmein se sahi kaunsa hai?");
        assertThat(only(issues(profile, Language.HI), "conflict").questionToAsk())
                .endsWith("हमें अलग-अलग जानकारी मिली है। आपने बताया: ₹1,40,00,000; दस्तावेज़ में है: ₹1,70,00,000। इनमें से सही कौन सा है?");
        assertThat(next(profile, Language.HINGLISH).text()).isEqualTo(issue.questionToAsk());
    }

    @Test
    void conflictAboutAFactNoRuleNeedsIsNotRaised() {
        var conflict = says(FactSource.SPEECH, true).accept(Claim.of(false, FactSource.DOCUMENT));

        assertThat(issues(SHOP.with("has_own_laboratory", conflict), Language.HINGLISH))
                .noneMatch(issue -> issue.check().equals("conflict"));
    }

    // --- ambiguous: unclear business category ---

    @Test
    void unclearCategoryListsWhatItCouldMeanAndHoldsBackThePathway() {
        var profile = SHOP.with("activities", ProfileField.MISSING).withUnclear("activities", new Profile.Unclear(
                "Main aate ka kaam karta hoon", List.of("grain_milling", "repacking", "retail"), FactSource.SPEECH));
        var names = RULES.field("activities").values();

        var issue = only(issues(profile, Language.HINGLISH), "unclear");
        assertThat(issue.type()).isEqualTo("ambiguous");
        assertThat(issue.questionToAsk()).isEqualTo("Aapne kaha: \"Main aate ka kaam karta hoon\". Iske kai matlab ho sakte hain: "
                + "1) " + names.get("grain_milling").get("hinglish") + "; 2) " + names.get("repacking").get("hinglish")
                + "; 3) " + names.get("retail").get("hinglish") + ". Inmein se kaunsa sahi hai? Ek se zyada bhi ho sakte hain.");
        assertThat(next(profile, Language.HINGLISH).text()).isEqualTo(issue.questionToAsk());
        assertThat(Engine.determine(RULES, profile.usableFacts(RULES)).pathway()).isNull();
    }

    @Test
    void unclearStatementKeepsAnOldValueFromCounting() {
        var profile = SHOP.withUnclear("activities", new Profile.Unclear("kuch aur bhi", List.of(), FactSource.SPEECH));

        assertThat(profile.usableFacts(RULES)).doesNotContainKey("activities");
        assertThat(only(issues(profile, Language.HI), "unclear").questionToAsk())
                .isEqualTo("आपने कहा: \"kuch aur bhi\"। " + RULES.field("activities").question().get("hi"));
    }

    // --- ambiguous: a value near a threshold ---

    @ParameterizedTest
    @CsvSource({"14000000, true", "15000000, true", "16400000, true", "13400000, false", "30000000, false",
            "460000000, true", "560000000, false"})
    void unconfirmedTurnoverNearALimitIsCheckedOnceMore(long turnover, boolean near) {
        var profile = SHOP.with("annual_turnover", says(FactSource.ORGANIZER, turnover));

        var found = issues(profile, Language.HINGLISH).stream().filter(issue -> issue.check().equals("near_threshold")).toList();

        assertThat(found).hasSize(near ? 1 : 0);
        if (near) {
            assertThat(found.getFirst().type()).isEqualTo("ambiguous");
            assertThat(next(profile, Language.HINGLISH).kind()).isEqualTo("confirm");
            assertThat(next(profile, Language.HINGLISH).text()).isEqualTo(found.getFirst().questionToAsk())
                    .contains("ki seema ke kaafi paas hai").endsWith("Kya yeh sahi hai?");
        }
    }

    @Test
    void limitsComeFromRulesYaml() {
        assertThat(Issues.limits(RULES, "annual_turnover")).containsExactly(15_000_000L, 500_000_000L);
        assertThat(Issues.nearestLimit(RULES, "annual_turnover", 14_000_000L, 0.10)).contains(15_000_000L);
    }

    @Test
    void confirmedTurnoverNearALimitIsNotAskedAgain() {
        var profile = SHOP.with("annual_turnover", confirmed(15_000_000L));

        assertThat(issues(profile, Language.HINGLISH)).noneMatch(issue -> issue.check().equals("near_threshold"));
    }

    // --- not_met ---

    @Test
    void conditionThatIsNotMetIsAnIssueWithoutAQuestion() {
        var profile = SHOP.with("annual_turnover", confirmed(1_000_000L)).with("special_products", confirmed(List.of("none")))
                .with("sells_on_own_platform", confirmed(false)).with("premises_in_multiple_states", confirmed(false))
                .with("supplies_other_states", confirmed(false)).with("has_potable_water", confirmed(false));

        var issue = only(issues(profile, Language.HINGLISH), "not_met");
        assertThat(issue.fields()).containsExactly("has_potable_water");
        assertThat(issue.questionToAsk()).isNull();
    }

    // --- golden profiles ---

    static Stream<Named<JsonNode>> golden() {
        return verifiedGoldenProfiles().stream().map(profile -> Named.of(profile.get("id").textValue(), profile));
    }

    /** The profile as the user left it: confirmed facts, and the open conflicts and unclear statements. */
    public static Profile profileOf(JsonNode golden) {
        var fields = new HashMap<String, ProfileField>();
        facts(golden).forEach((name, value) -> fields.put(name, confirmed(value)));
        var unclear = new HashMap<String, Profile.Unclear>();
        for (JsonNode open : golden.get("openIssues")) {
            String field = open.get("field").textValue();
            if (open.get("type").textValue().equals("conflict")) {
                var claims = new ArrayList<Claim>();
                open.get("values").forEach(value -> claims.add(Claim.of(RULES.read(field, value.get("value")),
                        FactSource.of(value.get("source").textValue()))));
                ProfileField conflict = ProfileField.MISSING;
                for (Claim claim : claims) {
                    conflict = conflict.accept(claim);
                }
                fields.put(field, conflict);
            } else {
                unclear.put(field, new Profile.Unclear(open.get("said").textValue(), List.of(), FactSource.SPEECH));
            }
        }
        return Profile.of(RULES, fields, unclear);
    }

    @ParameterizedTest
    @MethodSource("golden")
    void findsTheVerifiedIssuesOfEveryGoldenProfile(JsonNode golden) {
        var found = new HashSet<String>();
        issues(profileOf(golden), Language.HINGLISH).forEach(issue -> issue.fields().forEach(field -> found.add(issue.type() + " " + field)));

        var expected = new HashSet<String>();
        golden.at("/expected/issues").forEach(issue -> expected.add(issue.get("type").textValue() + " " + issue.get("field").textValue()));
        assertThat(found).isEqualTo(expected);
    }

    @ParameterizedTest
    @MethodSource("golden")
    void everyIssueThatCanBeAskedHasAQuestion(JsonNode golden) {
        for (Language language : Language.values()) {
            assertThat(issues(profileOf(golden), language)).allMatch(issue ->
                    issue.type().equals("not_met") ? issue.questionToAsk() == null : !issue.questionToAsk().isBlank());
        }
    }
}

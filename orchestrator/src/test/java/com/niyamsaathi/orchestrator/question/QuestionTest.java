package com.niyamsaathi.orchestrator.question;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import com.niyamsaathi.orchestrator.rules.Field;
import org.junit.jupiter.api.Test;

class QuestionTest {

    private static final Profile EMPTY = Profile.of(RULES, Map.of());
    private static final Profile SHOP = EMPTY.with("activities", confirmed(List.of("retail")))
            .with("has_existing_fssai_licence", confirmed(false)).with("premises_location", confirmed("ordinary"));

    private static ProfileField confirmed(Object value) {
        return ProfileField.MISSING.accept(Claim.of(value, FactSource.USER_CONFIRMED));
    }

    private static Question next(Profile profile, Language language) {
        return Question.next(RULES, profile, language).orElseThrow();
    }

    @Test
    void asksInTheLanguageOfTheSession() {
        var texts = RULES.field("activities").question();

        assertThat(next(EMPTY, Language.HI)).isEqualTo(new Question("activities", texts.get("hi"), "ask", null));
        assertThat(next(EMPTY, Language.HINGLISH)).isEqualTo(new Question("activities", texts.get("hinglish"), "ask", null));
    }

    @Test
    void readsAnUnconfirmedCriticalFactBack() {
        var profile = SHOP.with("annual_turnover", ProfileField.MISSING.accept(Claim.of(18_000_000L, FactSource.ORGANIZER)));

        var question = next(profile, Language.HINGLISH);

        assertThat(question.kind()).isEqualTo("confirm");
        assertThat(question.value()).isEqualTo(18_000_000L);
        assertThat(question.text()).startsWith(RULES.field("annual_turnover").question().get("hinglish"))
                .endsWith("Hamare paas yeh jaankari hai: Rs. 1,80,00,000. Kya yeh sahi hai?");
    }

    /** English words would be read out in the middle of a Hindi sentence. */
    @Test
    void readsListsAndOptionsBackInTheLanguageOfTheSession() {
        var activities = RULES.field("activities");
        var location = RULES.field("premises_location");

        assertThat(ReadBack.text(activities, List.of("repacking", "retail"), Language.HINGLISH))
                .endsWith(activities.values().get("repacking").get("hinglish") + "; "
                        + activities.values().get("retail").get("hinglish") + ". Kya yeh sahi hai?");
        assertThat(ReadBack.text(location, "railway_station", Language.HI)).endsWith(": रेलवे स्टेशन। क्या यह सही है?");
        assertThat(ReadBack.text(RULES.field("sells_on_own_platform"), false, Language.HI)).endsWith(": नहीं। क्या यह सही है?");
    }

    @Test
    void asksAgainWhileSourcesDisagree() {
        var conflict = ProfileField.MISSING.accept(Claim.of(14_000_000L, FactSource.SPEECH))
                .accept(Claim.of(17_000_000L, FactSource.DOCUMENT));

        var question = next(SHOP.with("annual_turnover", conflict), Language.HINGLISH);

        assertThat(question.field()).isEqualTo("annual_turnover");
        assertThat(question.kind()).isEqualTo("ask");
    }

    @Test
    void writesRupeesWithIndianCommas() {
        assertThat(Field.withIndianCommas(0)).isEqualTo("0");
        assertThat(Field.withIndianCommas(999)).isEqualTo("999");
        assertThat(Field.withIndianCommas(1_000)).isEqualTo("1,000");
        assertThat(Field.withIndianCommas(100_000)).isEqualTo("1,00,000");
        assertThat(Field.withIndianCommas(500_000_000)).isEqualTo("50,00,00,000");
    }
}

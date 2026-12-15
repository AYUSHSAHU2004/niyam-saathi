package com.niyamsaathi.orchestrator.profile;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static com.niyamsaathi.orchestrator.profile.FactSource.DOCUMENT;
import static com.niyamsaathi.orchestrator.profile.FactSource.ORGANIZER;
import static com.niyamsaathi.orchestrator.profile.FactSource.SPEECH;
import static com.niyamsaathi.orchestrator.profile.FactSource.USER_CONFIRMED;
import static com.niyamsaathi.orchestrator.profile.FieldStatus.CONFLICTING;
import static com.niyamsaathi.orchestrator.profile.FieldStatus.PROVIDED;
import static com.niyamsaathi.orchestrator.profile.FieldStatus.VERIFIED;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Every row of the table in ProfileField. */
class ProfileFieldTest {

    private static ProfileField after(Claim... claims) {
        ProfileField field = ProfileField.MISSING;
        for (Claim claim : claims) {
            field = field.accept(claim);
        }
        return field;
    }

    private static Claim says(FactSource source, long value) {
        return Claim.of(value, source);
    }

    @ParameterizedTest
    @EnumSource(value = FactSource.class, names = "USER_CONFIRMED", mode = EnumSource.Mode.EXCLUDE)
    void firstValueIsProvided(FactSource source) {
        var field = after(says(source, 1));

        assertThat(field.status()).isEqualTo(PROVIDED);
        assertThat(field.value()).isEqualTo(1L);
        assertThat(field.source()).isEqualTo(source);
    }

    @Test
    void confirmedValueIsVerifiedFromAnyStatus() {
        var missing = ProfileField.MISSING;
        var provided = after(says(ORGANIZER, 1));
        var conflicting = after(says(SPEECH, 1), says(DOCUMENT, 2));
        var verified = after(says(USER_CONFIRMED, 1));

        for (var before : List.of(missing, provided, conflicting, verified)) {
            assertThat(before.accept(says(USER_CONFIRMED, 2)))
                    .isEqualTo(new ProfileField(2L, USER_CONFIRMED, null, VERIFIED, null, List.of()));
        }
    }

    @ParameterizedTest
    @CsvSource({"SPEECH, DOCUMENT", "ORGANIZER, SPEECH", "USER_CONFIRMED, ORGANIZER", "USER_CONFIRMED, USER_CONFIRMED"})
    void sameValueChangesNothing(FactSource first, FactSource second) {
        var before = after(says(first, 1));

        assertThat(before.accept(says(second, 1))).isSameAs(before);
    }

    @ParameterizedTest
    @EnumSource(value = FactSource.class, names = {"SPEECH", "USER_CONFIRMED"})
    void userCorrectingTheirOwnWordsMustConfirmAgain(FactSource first) {
        var field = after(says(first, 1), says(SPEECH, 2));

        assertThat(field.status()).isEqualTo(PROVIDED);
        assertThat(field.value()).isEqualTo(2L);
    }

    @ParameterizedTest
    @CsvSource({"SPEECH, DOCUMENT", "DOCUMENT, SPEECH", "ORGANIZER, SPEECH", "ORGANIZER, DOCUMENT", "DOCUMENT, DOCUMENT",
            "USER_CONFIRMED, DOCUMENT", "USER_CONFIRMED, ORGANIZER"})
    void otherDifferencesAreConflictsWithoutAValue(FactSource first, FactSource second) {
        var field = after(says(first, 1), says(second, 2));

        assertThat(field.status()).isEqualTo(CONFLICTING);
        assertThat(field.value()).isNull();
        assertThat(field.claims()).containsExactly(says(first, 1), says(second, 2));
    }

    @Test
    void conflictStaysOpenUntilTheUserConfirms() {
        var conflict = after(says(SPEECH, 1), says(DOCUMENT, 2));

        assertThat(conflict.accept(says(SPEECH, 2))).isSameAs(conflict);
        assertThat(conflict.accept(says(ORGANIZER, 3)).claims()).hasSize(3);
        assertThat(conflict.accept(says(USER_CONFIRMED, 2)).status()).isEqualTo(VERIFIED);
    }

    @Test
    void confirmingKeepsTheWordsThatStatedTheValue() {
        var spoken = new Claim(1L, SPEECH, new BigDecimal("0.9"), "ek");
        var scanned = new Claim(2L, DOCUMENT, new BigDecimal("0.7"), "two");

        var settled = after(spoken, scanned, says(USER_CONFIRMED, 2));
        assertThat(settled.evidenceQuote()).isEqualTo("two");
        assertThat(settled.confidence()).isEqualTo(new BigDecimal("0.7"));

        var corrected = after(spoken, says(USER_CONFIRMED, 3));
        assertThat(corrected.evidenceQuote()).isNull();
    }

    @Test
    void rulesUseACriticalFactOnlyOnceItIsVerified() {
        var provided = after(Claim.of(true, ORGANIZER));
        var profile = Profile.of(RULES, Map.of(
                "sells_on_own_platform", provided,
                "has_pan", provided,
                "supplies_other_states", after(Claim.of(true, USER_CONFIRMED)),
                "has_potable_water", after(Claim.of(true, SPEECH), Claim.of(false, DOCUMENT))));

        assertThat(profile.usableFacts(RULES)).isEqualTo(Map.of("has_pan", true, "supplies_other_states", true));
    }

    @Test
    void newProfileHasEveryFieldAndNoValues() {
        var profile = Profile.of(RULES, Map.of());

        assertThat(profile.fields().keySet()).containsExactlyElementsOf(RULES.fields().keySet());
        assertThat(profile.fields().values()).containsOnly(ProfileField.MISSING);
    }
}

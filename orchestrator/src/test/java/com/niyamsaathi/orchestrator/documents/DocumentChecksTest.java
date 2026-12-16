package com.niyamsaathi.orchestrator.documents;

import static com.niyamsaathi.orchestrator.TestData.RULES;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class DocumentChecksTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    private static List<String> issues(String type, boolean readable, LocalDate issued, LocalDate expires) {
        return DocumentChecks.issues(type, new DocumentClient.Reading(readable, issued, expires, null, List.of()), TODAY);
    }

    @Test
    void unreadableDocumentHasOnlyThatIssue() {
        assertThat(issues("premises_proof", false, null, TODAY.minusYears(1))).containsExactly("unreadable");
    }

    @Test
    void expiredDocumentIsFlagged() {
        assertThat(issues("photo_id", true, null, TODAY.minusDays(1))).containsExactly("expired");
        assertThat(issues("photo_id", true, null, TODAY)).isEmpty();
    }

    @Test
    void rentAgreementMustRunForSixMoreMonths() {
        assertThat(issues("premises_proof", true, null, TODAY.plusMonths(5))).containsExactly("valid_less_than_6_months");
        assertThat(issues("premises_proof", true, null, TODAY.plusMonths(6))).isEmpty();
    }

    @Test
    void utilityBillMustBeAtMostThreeMonthsOld() {
        assertThat(issues("premises_proof", true, TODAY.minusMonths(3).minusDays(1), null)).containsExactly("older_than_3_months");
        assertThat(issues("premises_proof", true, TODAY.minusMonths(3), null)).isEmpty();
        assertThat(issues("photo_id", true, TODAY.minusYears(5), null)).isEmpty(); // the age limit is only for premises proof
    }

    /** The limits come from the official advisory, which rules.yaml cites. */
    @Test
    void dateLimitsAreTheOnesRulesYamlCites() {
        var quotes = RULES.rule("DOC-LIC-PREMISES-PROOF").citations().stream().map(c -> c.quote()).toList();

        assertThat(quotes).contains("it should have validity of at least six months on the date of the license application",
                "Bills should not be older than 3 months on the date of license application");
    }
}

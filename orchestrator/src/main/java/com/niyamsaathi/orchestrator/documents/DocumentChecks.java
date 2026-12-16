package com.niyamsaathi.orchestrator.documents;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * What can be wrong with an uploaded document. The date limits for proof of premises come from FSSAI's advisory of
 * 12 April 2024 (page 1), which rules.yaml cites under DOC-LIC-PREMISES-PROOF:
 * "it should have validity of at least six months on the date of the license application" and
 * "Bills should not be older than 3 months on the date of license application".
 */
public final class DocumentChecks {

    public static final String UNREADABLE = "unreadable";
    public static final String EXPIRED = "expired";
    public static final String VALID_LESS_THAN_6_MONTHS = "valid_less_than_6_months";
    public static final String OLDER_THAN_3_MONTHS = "older_than_3_months";

    private DocumentChecks() {
    }

    public static List<String> issues(String type, DocumentClient.Reading reading, LocalDate today) {
        if (!reading.readable()) {
            return List.of(UNREADABLE);
        }
        var issues = new ArrayList<String>();
        if (reading.expiresOn() != null && reading.expiresOn().isBefore(today)) {
            issues.add(EXPIRED);
        }
        if (type.equals("premises_proof")) {
            // A rent agreement has an end date. A utility bill only has the date it was issued.
            if (reading.expiresOn() != null) {
                if (!issues.contains(EXPIRED) && reading.expiresOn().isBefore(today.plusMonths(6))) {
                    issues.add(VALID_LESS_THAN_6_MONTHS);
                }
            } else if (reading.issuedOn() != null && reading.issuedOn().isBefore(today.minusMonths(3))) {
                issues.add(OLDER_THAN_3_MONTHS);
            }
        }
        return issues;
    }
}

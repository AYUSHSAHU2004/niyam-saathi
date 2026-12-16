package com.niyamsaathi.orchestrator.escalation;

import java.util.List;

import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.rules.Field;
import com.niyamsaathi.orchestrator.rules.Rule;

/** The exact questions for the authority, in English. They never promise approval or compliance (Hard rule 4). */
final class Texts {

    private Texts() {
    }

    static String outOfScope(Rule rule) {
        return "This food business is outside the new-application journey that this assistant covers. %s Which registration or "
                .formatted(sentence(rule.description())) + "licence process applies to it, and which office handles it?";
    }

    static String unclearRule(Rule rule) {
        return "%s The official material does not settle this. How should it be applied to this business?"
                .formatted(sentence(rule.description()));
    }

    static String stillConflicting(Field field, List<Claim> claims) {
        return "The applicant was asked twice about this, and the answers still disagree: \"%s\" The values given are %s. "
                .formatted(field.question().get("en"), Escalations.inWords(field, claims))
                + "Which value should the application use, and which document would settle it?";
    }

    static String stillUnclear(Field field, String said) {
        return "The applicant was asked twice about this, and the answer is still unclear: \"%s\" They said: \"%s\". "
                .formatted(field.question().get("en"), said) + "Which of the official categories applies to this business?";
    }

    static String lowConfidence(Field field, Claim claim) {
        return "This value could not be read with enough confidence, and the applicant has not confirmed it after two "
                + "questions: \"%s\" It was read as %s from %s, with confidence %s. Please check it with the applicant."
                .formatted(field.question().get("en"), field.describe(claim.value(), "en"), claim.source().code(),
                        claim.confidence().stripTrailingZeros().toPlainString());
    }

    static String guarantee() {
        return "The applicant asked for a promise of approval in advance. This assistant cannot promise approval or "
                + "compliance. Please explain to the applicant how the licensing authority decides an application.";
    }

    private static String sentence(String text) {
        String trimmed = text.strip();
        return trimmed.endsWith(".") ? trimmed : trimmed + ".";
    }
}

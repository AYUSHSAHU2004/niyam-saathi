package com.niyamsaathi.orchestrator.question;

import java.util.Optional;

import com.niyamsaathi.orchestrator.profile.FieldStatus;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.rules.RuleBook;

/**
 * The one question to ask now.
 *
 * @param value the value to read back, or null when kind is "ask"
 */
public record Question(String field, String text, String kind, Object value) {

    public static Optional<Question> next(RuleBook ruleBook, Profile profile, Language language) {
        return OpenFields.ranked(ruleBook, profile.usableFacts(ruleBook)).stream().findFirst().map(name -> {
            var field = ruleBook.field(name);
            var known = profile.field(name);
            String question = field.question().get(language.code());
            return known.status() == FieldStatus.PROVIDED
                    ? new Question(name, ReadBack.text(field, known.value(), language), "confirm", known.value())
                    : new Question(name, question, "ask", null);
        });
    }
}

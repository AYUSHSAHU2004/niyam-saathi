package com.niyamsaathi.orchestrator.issues;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.profile.FieldStatus;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.question.Language;
import com.niyamsaathi.orchestrator.question.Question;
import com.niyamsaathi.orchestrator.question.ReadBack;
import com.niyamsaathi.orchestrator.rules.RuleBook;

/**
 * The one question to ask now. The rules engine picks the fact (see Engine.openFields). An open issue about it gives the
 * words, so a conflict asks which value is right and an unclear statement lists what it could mean.
 */
public final class NextQuestion {

    private NextQuestion() {
    }

    /** @param escalated facts that were escalated after two asks, so they are not asked a third time */
    public static Optional<Question> of(RuleBook ruleBook, Profile profile, Determination determination, List<Issue> issues,
                                        Language language, Set<String> escalated) {
        return determination.openFields().stream().filter(name -> !escalated.contains(name)).findFirst().map(name -> {
            var known = profile.field(name);
            var issue = issues.stream().filter(candidate -> candidate.asksAbout(name)).findFirst();
            boolean readBack = known.status() == FieldStatus.PROVIDED && !profile.unclear().containsKey(name);
            if (readBack) {
                String text = issue.map(Issue::questionToAsk).orElse(ReadBack.text(ruleBook.field(name), known.value(), language));
                return new Question(name, text, "confirm", known.value());
            }
            String text = issue.map(Issue::questionToAsk).orElse(ruleBook.field(name).question().get(language.code()));
            return new Question(name, text, "ask", null);
        });
    }
}

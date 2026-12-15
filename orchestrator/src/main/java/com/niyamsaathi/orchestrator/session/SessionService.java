package com.niyamsaathi.orchestrator.session;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.FieldStatus;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import com.niyamsaathi.orchestrator.question.Language;
import com.niyamsaathi.orchestrator.question.Question;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SessionService {

    private final SessionRepository sessions;
    private final RuleBook ruleBook;

    SessionService(SessionRepository sessions, RuleBook ruleBook) {
        this.sessions = sessions;
        this.ruleBook = ruleBook;
    }

    public Session create(Language language) {
        return sessions.get(sessions.create(language));
    }

    @Transactional(readOnly = true)
    public Session get(UUID id) {
        return sessions.get(id);
    }

    @Transactional(readOnly = true)
    public Optional<Question> nextQuestion(UUID id) {
        Session session = sessions.get(id);
        return Question.next(ruleBook, session.profile(), session.language());
    }

    /** Fills in the profile from an organizer's file. One value that does not fit rejects the whole file. */
    public Session uploadOrganizerProfile(UUID id, Map<String, JsonNode> facts) {
        var claims = new LinkedHashMap<String, Claim>();
        facts.forEach((name, value) -> claims.put(name, Claim.of(ruleBook.read(name, value), FactSource.ORGANIZER)));
        return record(id, claims, "Organizer profile uploaded");
    }

    /** Records what the user typed, or a value that the user agreed to when it was read back. */
    public Session setFact(UUID id, String name, JsonNode value, boolean confirmed, String reason) {
        var claim = Claim.of(ruleBook.read(name, value), confirmed ? FactSource.USER_CONFIRMED : FactSource.SPEECH);
        String why = reason == null || reason.isBlank() ? confirmed ? "Confirmed by the user" : "Stated by the user" : reason;
        return record(id, Map.of(name, claim), why);
    }

    private Session record(UUID id, Map<String, Claim> claims, String reason) {
        Session session = sessions.getForUpdate(id);
        boolean changed = false;
        for (var entry : claims.entrySet()) {
            String name = entry.getKey();
            ProfileField before = session.profile().field(name);
            ProfileField after = before.accept(entry.getValue());
            if (after != before) {
                changed = true;
                sessions.saveField(id, name, after);
                boolean conflict = after.status() == FieldStatus.CONFLICTING;
                sessions.addHistory(id, name, before.value(), entry.getValue().value(),
                        IdMask.mask(reason) + (conflict ? " (conflicts with another source)" : ""));
            }
        }
        if (changed && session.state() == Session.State.INTAKE) {
            sessions.changeState(id, Session.State.INTAKE, Session.State.CLARIFY);
        }
        return sessions.get(id);
    }
}

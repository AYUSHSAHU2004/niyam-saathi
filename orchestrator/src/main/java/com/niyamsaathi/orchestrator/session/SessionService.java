package com.niyamsaathi.orchestrator.session;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.determination.Diff;
import com.niyamsaathi.orchestrator.determination.Engine;
import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.FieldStatus;
import com.niyamsaathi.orchestrator.profile.Profile;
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
    private final DeterminationRepository determinations;
    private final RuleBook ruleBook;

    SessionService(SessionRepository sessions, DeterminationRepository determinations, RuleBook ruleBook) {
        this.sessions = sessions;
        this.determinations = determinations;
        this.ruleBook = ruleBook;
    }

    @Transactional(readOnly = true)
    public Optional<DeterminationRepository.Saved> determination(UUID id) {
        sessions.get(id);
        return determinations.latest(id);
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
        boolean onlyAwaitingConfirmation = true;
        for (var entry : claims.entrySet()) {
            String name = entry.getKey();
            ProfileField before = session.profile().field(name);
            ProfileField after = before.accept(entry.getValue());
            if (after != before) {
                changed = true;
                onlyAwaitingConfirmation &= ruleBook.field(name).critical() && after.status() == FieldStatus.PROVIDED;
                sessions.saveField(id, name, after);
                boolean conflict = after.status() == FieldStatus.CONFLICTING;
                sessions.addHistory(id, name, before.value(), entry.getValue().value(),
                        IdMask.mask(reason) + (conflict ? " (conflicts with another source)" : ""));
            }
        }
        if (changed) {
            determine(session, sessions.get(id).profile(), !onlyAwaitingConfirmation);
        }
        return sessions.get(id);
    }

    /**
     * A fact changed: run the rules again, save the result if it is new, and move the session on.
     *
     * @param save false while the only change is a critical value that waits to be read back. It counts for nothing until
     *             then, and saving that would hide the real change, such as "from Registration to State licence".
     */
    private void determine(Session before, Profile after, boolean save) {
        Determination current = Engine.determine(ruleBook, after.usableFacts(ruleBook));
        if (save) {
            var previous = determinations.latestResult(before.id());
            if (previous.isEmpty()) {
                determinations.save(before.id(), current, null);
            } else if (!Diff.same(previous.get(), current)) {
                determinations.save(before.id(), current, Diff.describe(ruleBook, previous.get(), current));
            }
        }

        Session.State next = nextState(current);
        if (next != before.state()) {
            sessions.changeState(before.id(), before.state(), next);
        }
    }

    /** DETERMINE happens inside this request. DRAFT and PACK come with the outputs in Phases 16 and 17. */
    private static Session.State nextState(Determination determination) {
        if (!determination.openFields().isEmpty()) {
            return Session.State.CLARIFY;
        }
        if (determination.needsAuthority()) {
            return Session.State.ESCALATE;
        }
        return determination.pathway() != null ? Session.State.CHECKLIST : Session.State.CLARIFY;
    }
}

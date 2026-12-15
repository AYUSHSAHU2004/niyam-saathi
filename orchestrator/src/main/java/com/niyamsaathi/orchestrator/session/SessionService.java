package com.niyamsaathi.orchestrator.session;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.determination.Diff;
import com.niyamsaathi.orchestrator.determination.Engine;
import com.niyamsaathi.orchestrator.issues.Addresses;
import com.niyamsaathi.orchestrator.issues.Issue;
import com.niyamsaathi.orchestrator.issues.Issues;
import com.niyamsaathi.orchestrator.issues.NextQuestion;
import com.niyamsaathi.orchestrator.profile.Claim;
import com.niyamsaathi.orchestrator.profile.FactSource;
import com.niyamsaathi.orchestrator.profile.FieldStatus;
import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import com.niyamsaathi.orchestrator.question.Language;
import com.niyamsaathi.orchestrator.question.Question;
import com.niyamsaathi.orchestrator.rules.InvalidFactException;
import com.niyamsaathi.orchestrator.rules.RuleBook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SessionService {

    private static final String ADDRESS_FIELD = "premises_address_matches_id";

    private final SessionRepository sessions;
    private final DeterminationRepository determinations;
    private final IssueRepository issues;
    private final RuleBook ruleBook;
    private final double nearThresholdMargin;

    SessionService(SessionRepository sessions, DeterminationRepository determinations, IssueRepository issues, RuleBook ruleBook,
                   @Value("${checks.near-threshold-margin}") double nearThresholdMargin) {
        this.sessions = sessions;
        this.determinations = determinations;
        this.issues = issues;
        this.ruleBook = ruleBook;
        this.nearThresholdMargin = nearThresholdMargin;
    }

    @Transactional(readOnly = true)
    public Optional<DeterminationRepository.Saved> determination(UUID id) {
        sessions.get(id);
        return determinations.latest(id);
    }

    @Transactional(readOnly = true)
    public List<IssueRepository.Stored> issues(UUID id) {
        sessions.get(id);
        return issues.open(id);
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
        Determination determination = Engine.determine(ruleBook, session.profile().usableFacts(ruleBook));
        return NextQuestion.of(ruleBook, session.profile(), determination, currentIssues(session, determination),
                session.language());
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

    /** Records words that could mean more than one value. The field counts as unknown until the user picks one. */
    public Session recordUnclear(UUID id, String name, String said, List<JsonNode> options) {
        ruleBook.field(name);
        var values = new ArrayList<Object>();
        options.forEach(option -> values.add(issues.readOption(name, option)));
        if (said == null || said.isBlank()) {
            throw new InvalidFactException(name + " needs the words that were said");
        }
        return recordUnclear(id, name, new Profile.Unclear(IdMask.mask(said), values, FactSource.SPEECH));
    }

    /**
     * Compares the address on the photo ID with the address of the premises. Phase 13 reads both from documents. A clear
     * answer becomes the documents' value for premises_address_matches_id, so it conflicts with a different answer from the
     * user. An unclear one is asked about.
     */
    public Session compareAddresses(UUID id, String idAddress, String premisesAddress) {
        return switch (Addresses.compare(idAddress, premisesAddress)) {
            case SAME -> record(id, Map.of(ADDRESS_FIELD, Claim.of(true, FactSource.DOCUMENT)), "Addresses on the documents match");
            case DIFFERENT -> record(id, Map.of(ADDRESS_FIELD, Claim.of(false, FactSource.DOCUMENT)), "Addresses on the documents differ");
            case UNSURE -> {
                String said = switch (sessions.get(id).language()) {
                    case HI -> "फ़ोटो आईडी पर पता है \"%s\" और बिज़नेस का पता है \"%s\"".formatted(idAddress, premisesAddress);
                    case HINGLISH -> "photo ID par pata hai \"%s\" aur business ka pata hai \"%s\"".formatted(idAddress, premisesAddress);
                };
                yield recordUnclear(id, ADDRESS_FIELD, new Profile.Unclear(said, List.of(true, false), FactSource.DOCUMENT));
            }
        };
    }

    private Session recordUnclear(UUID id, String name, Profile.Unclear statement) {
        Session session = sessions.getForUpdate(id);
        issues.addUnclear(id, name, statement);
        determine(session, sessions.get(id).profile(), true);
        return sessions.get(id);
    }

    private Session record(UUID id, Map<String, Claim> claims, String reason) {
        Session session = sessions.getForUpdate(id);
        boolean changed = false;
        boolean onlyAwaitingConfirmation = true;
        for (var entry : claims.entrySet()) {
            String name = entry.getKey();
            if (session.profile().unclear().containsKey(name)) {
                issues.settleUnclear(id, name); // a value for the field settles what was unclear about it
                changed = true;
                onlyAwaitingConfirmation = false;
            }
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
     * Something changed: run the rules again, save the result if it is new, update the open issues, and move the session on.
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
        issues.sync(before.id(), Issues.current(ruleBook, after, current, before.language(), nearThresholdMargin));

        Session.State next = nextState(current);
        if (next != before.state()) {
            sessions.changeState(before.id(), before.state(), next);
        }
    }

    private List<Issue> currentIssues(Session session, Determination determination) {
        return Issues.current(ruleBook, session.profile(), determination, session.language(), nearThresholdMargin);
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

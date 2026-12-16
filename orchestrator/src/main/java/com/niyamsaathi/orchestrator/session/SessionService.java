package com.niyamsaathi.orchestrator.session;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.determination.Determination;
import com.niyamsaathi.orchestrator.determination.Diff;
import com.niyamsaathi.orchestrator.determination.Engine;
import com.niyamsaathi.orchestrator.escalation.Escalation;
import com.niyamsaathi.orchestrator.escalation.Escalations;
import com.niyamsaathi.orchestrator.escalation.GuaranteeRequest;
import com.niyamsaathi.orchestrator.issues.Addresses;
import com.niyamsaathi.orchestrator.issues.Checks;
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
    private final EscalationRepository escalations;
    private final RuleBook ruleBook;
    private final Checks checks;
    private final ExtractionClient extraction;

    SessionService(SessionRepository sessions, DeterminationRepository determinations, IssueRepository issues,
                   EscalationRepository escalations, RuleBook ruleBook, ExtractionClient extraction,
                   @Value("${checks.near-threshold-margin}") double nearThresholdMargin,
                   @Value("${checks.min-confidence}") double minConfidence) {
        this.sessions = sessions;
        this.determinations = determinations;
        this.issues = issues;
        this.escalations = escalations;
        this.ruleBook = ruleBook;
        this.checks = new Checks(nearThresholdMargin, minConfidence);
        this.extraction = extraction;
    }

    /** The reply to one message, and the session after it (docs/api/orchestrator.yaml, Reply). */
    public record Reply(String text, Session session) {
    }

    /**
     * Handles what the user said or typed: a request for a guarantee is escalated and declined, and every fact the AI
     * service found is recorded as said, with its confidence and words. The rules then run as for any other change. The
     * reply is the next question, so one question is asked at a time.
     */
    public Reply handleMessage(UUID id, String text) {
        Language language = sessions.get(id).language();
        boolean guarantee = checkForGuaranteeRequest(id, text);

        var facts = extraction.extract(text, List.copyOf(ruleBook.fields().keySet()));
        for (var fact : facts) {
            if (fact.value() != null && !fact.value().isNull() && ruleBook.fields().containsKey(fact.field())) {
                setFact(id, fact.field(), fact.value(), false, "Said by the user", fact.confidence(), fact.evidenceQuote());
            }
        }

        var parts = new ArrayList<String>();
        if (guarantee) {
            parts.add(Replies.noGuarantee(language));
        }
        parts.add(nextQuestion(id).map(Question::text).orElse(Replies.nothingToAsk(language)));
        return new Reply(String.join(" ", parts), sessions.get(id));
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

    @Transactional(readOnly = true)
    public List<EscalationRepository.Stored> escalations(UUID id) {
        sessions.get(id);
        return escalations.open(id);
    }

    public Session create(Language language) {
        return sessions.get(sessions.create(language));
    }

    @Transactional(readOnly = true)
    public Session get(UUID id) {
        return sessions.get(id);
    }

    /** Never a fact that was escalated after two asks: it is not asked a third time. */
    @Transactional(readOnly = true)
    public Optional<Question> nextQuestion(UUID id) {
        Session session = sessions.get(id);
        Determination determination = determine(session.profile());
        var current = Issues.current(ruleBook, session.profile(), determination, session.language(), checks);
        return NextQuestion.of(ruleBook, session.profile(), determination, current, session.language(), escalatedFields(id));
    }

    /** Fills in the profile from an organizer's file. One value that does not fit rejects the whole file. */
    public Session uploadOrganizerProfile(UUID id, Map<String, JsonNode> facts) {
        var claims = new LinkedHashMap<String, Claim>();
        facts.forEach((name, value) -> claims.put(name, Claim.of(ruleBook.read(name, value), FactSource.ORGANIZER)));
        return record(id, claims, "Organizer profile uploaded");
    }

    /**
     * Records what the user typed or said, or a value that the user agreed to when it was read back.
     *
     * @param confidence    from speech extraction (Phase 11), or null
     * @param evidenceQuote the words that state the value, or null
     */
    public Session setFact(UUID id, String name, JsonNode value, boolean confirmed, String reason, BigDecimal confidence,
                           String evidenceQuote) {
        var claim = new Claim(ruleBook.read(name, value), confirmed ? FactSource.USER_CONFIRMED : FactSource.SPEECH, confidence,
                evidenceQuote == null ? null : IdMask.mask(evidenceQuote));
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

    /**
     * Checks what the user said for a request to guarantee approval. If there is one, it is escalated and never promised
     * (Hard rules 4 and 7). Phase 11 calls this for every message.
     *
     * @return true if the words asked for a guarantee
     */
    public boolean checkForGuaranteeRequest(UUID id, String said) {
        if (!GuaranteeRequest.isAsking(said)) {
            return false;
        }
        Session session = sessions.getForUpdate(id);
        escalations.add(id, GuaranteeRequest.escalation(IdMask.mask(said), determine(session.profile())));
        refresh(session, session.profile(), false, Set.of());
        return true;
    }

    private Session recordUnclear(UUID id, String name, Profile.Unclear statement) {
        Session session = sessions.getForUpdate(id);
        issues.addUnclear(id, name, statement); // counts an unclear answer to an unclear statement as one more ask
        refresh(session, sessions.get(id).profile(), true, Set.of());
        return sessions.get(id);
    }

    private Session record(UUID id, Map<String, Claim> claims, String reason) {
        Session session = sessions.getForUpdate(id);
        var awaitingAnswer = issues.settledByAnswers(id);
        var answered = new HashSet<String>();
        boolean changed = false;
        boolean onlyAwaitingConfirmation = true;
        for (var entry : claims.entrySet()) {
            String name = entry.getKey();
            if (awaitingAnswer.contains(name)) {
                answered.add(name);
                changed = true; // even the same answer again counts as asked once more
            }
            if (session.profile().unclear().containsKey(name)) {
                issues.settleUnclear(id, name); // a value for the field settles what was unclear about it
                onlyAwaitingConfirmation = false;
            }
            ProfileField before = session.profile().field(name);
            ProfileField after = before.accept(entry.getValue());
            if (after != before) {
                changed = true;
                boolean waitsForReadBack = after.status() == FieldStatus.PROVIDED
                        && (ruleBook.field(name).critical() || Profile.isUnsure(after, checks.minConfidence()));
                onlyAwaitingConfirmation &= waitsForReadBack;
                sessions.saveField(id, name, after);
                boolean conflict = after.status() == FieldStatus.CONFLICTING;
                sessions.addHistory(id, name, before.value(), entry.getValue().value(),
                        IdMask.mask(reason) + (conflict ? " (conflicts with another source)" : ""));
            }
        }
        if (changed) {
            refresh(session, sessions.get(id).profile(), !onlyAwaitingConfirmation, answered);
        }
        return sessions.get(id);
    }

    private Determination determine(Profile profile) {
        return Engine.determine(ruleBook, profile.usableFacts(ruleBook, checks.minConfidence()));
    }

    /**
     * Something changed: run the rules again, save the result if it is new, update issues and escalations, and move the
     * session on.
     *
     * @param save     false while the only change is a value that waits to be read back. It counts for nothing until then,
     *                 and saving that would hide the real change, such as "from Registration to State licence".
     * @param answered fields the user just answered about, to count asks
     */
    private void refresh(Session before, Profile after, boolean save, Set<String> answered) {
        UUID id = before.id();
        Determination current = determine(after);
        if (save) {
            var previous = determinations.latestResult(id);
            if (previous.isEmpty()) {
                determinations.save(id, current, null);
            } else if (!Diff.same(previous.get(), current)) {
                determinations.save(id, current, Diff.describe(ruleBook, previous.get(), current));
            }
        }
        List<Issue> openIssues = Issues.current(ruleBook, after, current, before.language(), checks);
        issues.sync(id, openIssues, answered);
        List<Escalation> triggered = Escalations.current(ruleBook, after, current, issues.asked(id), checks.minConfidence());
        escalations.sync(id, triggered);

        Session.State next = nextState(current, escalatedFields(id), !escalations.open(id).isEmpty());
        if (next != before.state()) {
            sessions.changeState(id, before.state(), next);
        }
    }

    private Set<String> escalatedFields(UUID id) {
        var fields = new HashSet<String>();
        escalations.open(id).stream().map(EscalationRepository.Stored::subject)
                .filter(subject -> subject != null && ruleBook.fields().containsKey(subject)).forEach(fields::add);
        return fields;
    }

    /**
     * CLARIFY while something can still be asked, then ESCALATE if anything is escalated, else CHECKLIST once there is a
     * pathway. DETERMINE happens inside each request. DRAFT and PACK come with the outputs in Phases 16 and 17.
     */
    private static Session.State nextState(Determination determination, Set<String> escalatedFields, boolean anyEscalation) {
        if (determination.openFields().stream().anyMatch(field -> !escalatedFields.contains(field))) {
            return Session.State.CLARIFY;
        }
        if (anyEscalation) {
            return Session.State.ESCALATE;
        }
        return determination.pathway() != null ? Session.State.CHECKLIST : Session.State.CLARIFY;
    }
}

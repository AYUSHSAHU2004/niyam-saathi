package com.niyamsaathi.orchestrator.session;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.niyamsaathi.orchestrator.profile.ProfileField;
import com.niyamsaathi.orchestrator.question.Language;
import com.niyamsaathi.orchestrator.question.Question;
import com.niyamsaathi.orchestrator.rules.InvalidFactException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The contract is docs/api/orchestrator.yaml. */
@RestController
@RequestMapping("/sessions")
public class SessionController {

    private final SessionService sessions;

    SessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    // Jackson turns an exception in a constructor into an unreadable request, which ErrorHandler answers with 400

    record NewSession(Language language) {
        NewSession {
            Objects.requireNonNull(language);
        }
    }

    record OrganizerProfile(Map<String, JsonNode> facts) {
        OrganizerProfile {
            Objects.requireNonNull(facts);
        }
    }

    record Fact(@JsonProperty(required = true) JsonNode value, @JsonProperty(required = true) boolean confirmed, String reason,
                BigDecimal confidence, String evidenceQuote) {
        Fact {
            if (confidence != null && (confidence.signum() < 0 || confidence.compareTo(BigDecimal.ONE) > 0)) {
                throw new IllegalArgumentException("confidence must be from 0 to 1");
            }
        }
    }

    record UnclearFact(String said, List<JsonNode> options) {
        UnclearFact {
            Objects.requireNonNull(said);
            Objects.requireNonNull(options);
        }
    }

    record SessionView(UUID id, Session.State state, Language language, String createdAt, Map<String, ProfileField> profile) {

        static SessionView of(Session session) {
            return new SessionView(session.id(), session.state(), session.language(), session.createdAt().toString(),
                    session.profile().fields());
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SessionView create(@RequestBody NewSession request) {
        return SessionView.of(sessions.create(request.language()));
    }

    @GetMapping("/{id}")
    SessionView get(@PathVariable UUID id) {
        return SessionView.of(sessions.get(id));
    }

    @PostMapping("/{id}/organizer-profile")
    SessionView uploadOrganizerProfile(@PathVariable UUID id, @RequestBody OrganizerProfile request) {
        return SessionView.of(sessions.uploadOrganizerProfile(id, request.facts()));
    }

    @PutMapping("/{id}/facts/{field}")
    SessionView setFact(@PathVariable UUID id, @PathVariable String field, @RequestBody Fact fact) {
        return SessionView.of(sessions.setFact(id, field, fact.value(), fact.confirmed(), fact.reason(), fact.confidence(),
                fact.evidenceQuote()));
    }

    @GetMapping("/{id}/determination")
    ResponseEntity<DeterminationRepository.Saved> determination(@PathVariable UUID id) {
        return sessions.determination(id).map(ResponseEntity::ok)
                .orElseThrow(() -> new NoResultYetException("There is no result yet. Give at least one fact first."));
    }

    @PostMapping("/{id}/facts/{field}/unclear")
    SessionView recordUnclear(@PathVariable UUID id, @PathVariable String field, @RequestBody UnclearFact request) {
        return SessionView.of(sessions.recordUnclear(id, field, request.said(), request.options()));
    }

    record Message(String text) {
        Message {
            if (text == null || text.isBlank()) {
                throw new IllegalArgumentException("text is required");
            }
        }
    }

    record ReplyView(String text, SessionView session) {
    }

    @PostMapping("/{id}/messages")
    ReplyView message(@PathVariable UUID id, @RequestBody Message message) {
        var reply = sessions.handleMessage(id, message.text());
        return new ReplyView(reply.text(), SessionView.of(reply.session()));
    }

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    SessionService.DocumentView uploadDocument(@PathVariable UUID id, @RequestParam("file") MultipartFile file,
                                               @RequestParam("type") String type) throws IOException {
        if (file.isEmpty() || file.getContentType() == null) {
            throw new InvalidFactException("file is empty");
        }
        return sessions.uploadDocument(id, type, file.getBytes(), file.getContentType());
    }

    @GetMapping("/{id}/escalations")
    List<EscalationRepository.Stored> escalations(@PathVariable UUID id) {
        return sessions.escalations(id);
    }

    @GetMapping("/{id}/issues")
    List<IssueRepository.Stored> issues(@PathVariable UUID id) {
        return sessions.issues(id);
    }

    @GetMapping("/{id}/next-question")
    ResponseEntity<Question> nextQuestion(@PathVariable UUID id) {
        return sessions.nextQuestion(id).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }
}

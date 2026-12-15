package com.niyamsaathi.orchestrator.session;

import java.time.Instant;
import java.util.UUID;

import com.niyamsaathi.orchestrator.profile.Profile;
import com.niyamsaathi.orchestrator.question.Language;

public record Session(UUID id, State state, Language language, Instant createdAt, Profile profile) {

    /** The state machine is drawn in docs/architecture.md. */
    public enum State { INTAKE, CLARIFY, DETERMINE, CHECKLIST, DRAFT, ESCALATE, PACK }
}

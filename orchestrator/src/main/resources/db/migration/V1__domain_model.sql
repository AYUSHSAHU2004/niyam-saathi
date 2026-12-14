-- Domain model. Field, rule and document names come from /rules, so they are stored as text and not listed here.
-- ID numbers must be masked before anything is written (Hard rule 9).

CREATE EXTENSION IF NOT EXISTS vector;  -- used from Phase 10

CREATE TABLE session (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    state      text NOT NULL DEFAULT 'INTAKE'
               CHECK (state IN ('INTAKE', 'CLARIFY', 'DETERMINE', 'CHECKLIST', 'DRAFT', 'ESCALATE', 'PACK')),
    language   text NOT NULL CHECK (language IN ('hi', 'hinglish')),
    created_at timestamptz NOT NULL DEFAULT now()
);

-- The business profile: one row for each field
CREATE TABLE profile_field (
    session_id     uuid NOT NULL REFERENCES session,
    name           text NOT NULL,
    value          jsonb,
    source         text CHECK (source IN ('organizer', 'speech', 'document', 'user_confirmed')),
    confidence     numeric(4, 3) CHECK (confidence BETWEEN 0 AND 1),
    status         text NOT NULL CHECK (status IN ('missing', 'provided', 'conflicting', 'verified')),
    evidence_quote text,
    PRIMARY KEY (session_id, name),
    CHECK (status <> 'missing' OR value IS NULL),
    CHECK (status NOT IN ('provided', 'verified') OR (value IS NOT NULL AND source IS NOT NULL))
);

-- Every change to a fact. Rows are only added.
CREATE TABLE fact_history (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES session,
    field_name text NOT NULL,
    old_value  jsonb,
    new_value  jsonb,
    reason     text NOT NULL,
    changed_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE document (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id       uuid NOT NULL REFERENCES session,
    type             text NOT NULL,
    extracted_fields jsonb NOT NULL DEFAULT '{}',
    issues           jsonb NOT NULL DEFAULT '[]',
    created_at       timestamptz NOT NULL DEFAULT now()
);

-- One row for each run of the rules engine. The newest row is the current result.
CREATE TABLE determination (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id         uuid NOT NULL REFERENCES session,
    pathway            text CHECK (pathway IN ('REGISTRATION', 'STATE_LICENCE', 'CENTRAL_LICENCE')),  -- null: none yet
    rule_trace         jsonb NOT NULL,
    diff_from_previous text,
    created_at         timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE requirement (
    determination_id bigint NOT NULL REFERENCES determination,
    rule_id          text NOT NULL,
    status           text NOT NULL CHECK (status IN ('APPLICABLE', 'CONDITIONAL', 'INAPPLICABLE', 'UNRESOLVED')),
    explanation      text NOT NULL,
    citations        jsonb NOT NULL CHECK (jsonb_typeof(citations) = 'array' AND citations <> '[]'),  -- Hard rule 3
    PRIMARY KEY (determination_id, rule_id)                                                             -- Hard rule 5
);

CREATE TABLE issue (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id      uuid NOT NULL REFERENCES session,
    type            text NOT NULL CHECK (type IN ('missing', 'conflict', 'ambiguous', 'not_met')),
    fields          text[] NOT NULL,
    question_to_ask text,
    times_asked     int NOT NULL DEFAULT 0 CHECK (times_asked >= 0),
    created_at      timestamptz NOT NULL DEFAULT now(),
    resolved_at     timestamptz
);

CREATE TABLE escalation (
    id                     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id             uuid NOT NULL REFERENCES session,
    reason                 text NOT NULL CHECK (reason IN
                           ('RULE_UNRESOLVED', 'STILL_OPEN_AFTER_TWO_ASKS', 'LOW_CONFIDENCE', 'OUT_OF_SCOPE', 'GUARANTEE_REQUESTED')),
    facts                  jsonb NOT NULL,
    citations              jsonb NOT NULL DEFAULT '[]',
    question_for_authority text,
    created_at             timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE decision_pack (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id       uuid NOT NULL REFERENCES session,
    determination_id bigint NOT NULL REFERENCES determination,
    content          jsonb NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now()
);

-- Everything the decision pack's audit trail needs, such as model versions and state changes. Rows are only added.
CREATE TABLE audit_event (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES session,
    type       text NOT NULL,
    details    jsonb NOT NULL DEFAULT '{}',
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX ON fact_history (session_id);
CREATE INDEX ON document (session_id);
CREATE INDEX ON determination (session_id, id DESC);
CREATE INDEX ON issue (session_id);
CREATE INDEX ON escalation (session_id);
CREATE INDEX ON decision_pack (session_id);
CREATE INDEX ON audit_event (session_id);

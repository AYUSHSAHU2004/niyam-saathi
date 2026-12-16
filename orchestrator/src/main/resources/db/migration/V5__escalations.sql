-- A value read with low confidence is a new kind of ambiguous issue
DO $$
DECLARE
    old record;
BEGIN
    FOR old IN SELECT conname FROM pg_constraint
               WHERE conrelid = 'issue'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%near_threshold%'
    LOOP
        EXECUTE format('ALTER TABLE issue DROP CONSTRAINT %I', old.conname);
    END LOOP;
END $$;

ALTER TABLE issue
    ADD CONSTRAINT issue_known_check
        CHECK ("check" IN ('missing', 'conflict', 'unclear', 'near_threshold', 'low_confidence', 'not_met')),
    ADD CONSTRAINT issue_ambiguous_checks
        CHECK (("check" IN ('unclear', 'near_threshold', 'low_confidence')) = (type = 'ambiguous'));

-- What an escalation is about (a rule or a field), and when its cause went away
ALTER TABLE escalation
    ADD COLUMN subject text,
    ADD COLUMN resolved_at timestamptz,
    ALTER COLUMN question_for_authority SET NOT NULL;

-- One open escalation for each reason and subject. A guarantee request is a record of what was said, so it can repeat.
CREATE UNIQUE INDEX escalation_open_once ON escalation (session_id, reason, subject)
    WHERE resolved_at IS NULL AND reason <> 'GUARANTEE_REQUESTED';

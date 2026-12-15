-- Which check found an issue, and what an unclear statement said and could mean
ALTER TABLE issue
    ADD COLUMN "check" text NOT NULL CHECK ("check" IN ('missing', 'conflict', 'unclear', 'near_threshold', 'not_met')),
    ADD COLUMN details jsonb NOT NULL DEFAULT '{}',
    ADD CHECK (("check" IN ('unclear', 'near_threshold')) = (type = 'ambiguous'));

-- One open issue for each check and set of fields
CREATE UNIQUE INDEX issue_open_once ON issue (session_id, "check", fields) WHERE resolved_at IS NULL;

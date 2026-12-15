-- Whether an applicable condition is met, and which facts keep a requirement open
ALTER TABLE requirement
    ADD COLUMN met text CHECK (met IN ('TRUE', 'FALSE', 'UNKNOWN')),
    ADD COLUMN waiting_for text[] NOT NULL DEFAULT '{}';

-- Every fact the result was based on, so the next result can say which facts changed
ALTER TABLE determination
    ADD COLUMN facts jsonb NOT NULL DEFAULT '{}';

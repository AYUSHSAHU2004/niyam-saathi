-- While sources disagree, the fact has no value. Every claim is kept, so the user can be asked which one is right.
ALTER TABLE profile_field
    ADD COLUMN claims jsonb NOT NULL DEFAULT '[]',
    ADD CHECK (CASE WHEN status = 'conflicting'
                    THEN value IS NULL AND jsonb_array_length(claims) >= 2
                    ELSE claims = '[]' END);

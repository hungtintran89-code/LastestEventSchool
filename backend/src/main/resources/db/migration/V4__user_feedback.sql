-- Additive M06 migration for user upgrade feedback to admin. V1/V2/V3 remain immutable.
CREATE TABLE user_feedback (
    id uuid PRIMARY KEY,
    category varchar(32) NOT NULL CHECK (category IN ('FEATURE_REQUEST', 'NEW_SOURCE', 'BUG_REPORT', 'OTHER')),
    message text NOT NULL CHECK (btrim(message) <> '' AND char_length(message) <= 1000),
    contact text CHECK (contact IS NULL OR (btrim(contact) <> '' AND char_length(contact) <= 120)),
    status varchar(16) NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW', 'READ', 'ARCHIVED')),
    created_at timestamptz NOT NULL
);

CREATE INDEX user_feedback_status_created_idx ON user_feedback (status, created_at DESC, id DESC);
CREATE INDEX user_feedback_created_idx ON user_feedback (created_at DESC, id DESC);

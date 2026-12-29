CREATE TABLE faculties (
    id uuid PRIMARY KEY,
    faculty_key varchar(64) NOT NULL UNIQUE CHECK (btrim(faculty_key) <> ''),
    name text NOT NULL CHECK (btrim(name) <> '')
);

CREATE TABLE sources (
    id uuid PRIMARY KEY,
    source_key varchar(128) NOT NULL UNIQUE CHECK (btrim(source_key) <> ''),
    name text NOT NULL CHECK (btrim(name) <> ''),
    kind varchar(32) NOT NULL CHECK (kind IN ('FACEBOOK_PAGE', 'WEBSITE')),
    url text NOT NULL CHECK (url ~ '^https://[^/[:space:]]+'),
    university_wide boolean NOT NULL DEFAULT false,
    enabled boolean NOT NULL DEFAULT false,
    last_attempt_at timestamptz,
    last_success_at timestamptz
);

CREATE TABLE source_faculties (
    source_id uuid NOT NULL REFERENCES sources(id),
    faculty_id uuid NOT NULL REFERENCES faculties(id),
    PRIMARY KEY (source_id, faculty_id)
);

CREATE TABLE announcements (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES sources(id),
    external_id varchar(256) NOT NULL CHECK (btrim(external_id) <> ''),
    canonical_url text NOT NULL CHECK (canonical_url ~ '^https://[^/[:space:]]+'),
    title text,
    content_text text NOT NULL DEFAULT '',
    media_references jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(media_references) = 'array'),
    content_state varchar(32) NOT NULL CHECK (content_state IN ('PRESENT', 'NO_CAPTION', 'UNAVAILABLE', 'PARTIAL')),
    content_hash varchar(64) NOT NULL CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    published_at timestamptz,
    first_seen_at timestamptz NOT NULL,
    last_seen_at timestamptz NOT NULL,
    CHECK ((content_state IN ('PRESENT', 'PARTIAL') AND btrim(content_text) <> '') OR (content_state IN ('NO_CAPTION', 'UNAVAILABLE') AND content_text = '')),
    CHECK (last_seen_at >= first_seen_at),
    UNIQUE (source_id, external_id)
);
CREATE INDEX announcements_feed_idx ON announcements ((coalesce(published_at, first_seen_at)) DESC, id DESC);
CREATE INDEX announcements_source_feed_idx ON announcements (source_id, (coalesce(published_at, first_seen_at)) DESC, id DESC);

CREATE TABLE announcement_revisions (
    id uuid PRIMARY KEY,
    announcement_id uuid NOT NULL REFERENCES announcements(id),
    revision_no integer NOT NULL CHECK (revision_no > 0),
    canonical_url text NOT NULL CHECK (canonical_url ~ '^https://[^/[:space:]]+'),
    title text,
    content_text text NOT NULL,
    media_references jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(media_references) = 'array'),
    content_state varchar(32) NOT NULL CHECK (content_state IN ('PRESENT', 'NO_CAPTION', 'UNAVAILABLE', 'PARTIAL')),
    content_hash varchar(64) NOT NULL CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    published_at timestamptz,
    observed_at timestamptz NOT NULL,
    CHECK ((content_state IN ('PRESENT', 'PARTIAL') AND btrim(content_text) <> '') OR (content_state IN ('NO_CAPTION', 'UNAVAILABLE') AND content_text = '')),
    UNIQUE (announcement_id, revision_no)
);

CREATE TABLE crawl_runs (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES sources(id),
    mode varchar(32) NOT NULL CHECK (mode IN ('INITIAL_IMPORT', 'SCHEDULED', 'RECOVERY', 'MANUAL')),
    status varchar(32) NOT NULL CHECK (status IN ('RUNNING', 'SUCCESS', 'PARTIAL', 'FAILED', 'BLOCKED')),
    started_at timestamptz NOT NULL,
    finished_at timestamptz,
    received_count integer NOT NULL DEFAULT 0 CHECK (received_count >= 0),
    inserted_count integer NOT NULL DEFAULT 0 CHECK (inserted_count >= 0),
    revised_count integer NOT NULL DEFAULT 0 CHECK (revised_count >= 0),
    warning_codes jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(warning_codes) = 'array'),
    error_code varchar(64),
    CHECK ((status = 'RUNNING' AND finished_at IS NULL) OR (status <> 'RUNNING' AND finished_at IS NOT NULL AND finished_at >= started_at)),
    UNIQUE (id, source_id)
);
CREATE INDEX crawl_runs_source_started_idx ON crawl_runs(source_id, started_at DESC);

CREATE TABLE source_checkpoints (
    source_id uuid PRIMARY KEY REFERENCES sources(id),
    last_completed_run_id uuid,
    resume_cursor text,
    cursor_expires_at timestamptz,
    known_boundary_ids jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(known_boundary_ids) = 'array'),
    needs_recovery boolean NOT NULL DEFAULT true,
    updated_at timestamptz NOT NULL,
    FOREIGN KEY (last_completed_run_id, source_id) REFERENCES crawl_runs(id, source_id)
);

CREATE TABLE notification_policies (
    target_key varchar(128) PRIMARY KEY CHECK (btrim(target_key) <> ''),
    enabled boolean NOT NULL DEFAULT false,
    activate_from timestamptz,
    CHECK (NOT enabled OR activate_from IS NOT NULL)
);

CREATE TABLE notification_outbox (
    id uuid PRIMARY KEY,
    announcement_id uuid NOT NULL REFERENCES announcements(id),
    event_type varchar(32) NOT NULL CHECK (event_type = 'NEW_POST'),
    target_key varchar(128) NOT NULL REFERENCES notification_policies(target_key),
    state varchar(32) NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING', 'PROCESSING', 'RETRY', 'SENT', 'UNCERTAIN', 'DEAD', 'CANCELLED')),
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    created_at timestamptz NOT NULL,
    next_attempt_at timestamptz NOT NULL,
    lease_owner varchar(128),
    lease_until timestamptz,
    message_id text,
    sent_at timestamptz,
    last_error_code varchar(64),
    CHECK (state <> 'PROCESSING' OR (lease_owner IS NOT NULL AND lease_until IS NOT NULL)),
    CHECK (state <> 'SENT' OR (message_id IS NOT NULL AND sent_at IS NOT NULL)),
    UNIQUE (announcement_id, event_type, target_key)
);
CREATE INDEX notification_outbox_due_idx ON notification_outbox(next_attempt_at, id)
    WHERE state IN ('PENDING', 'RETRY');

-- No seed posts, enabled sources, notification policy or outbox trigger.
-- IDs, timestamps and activation are supplied by the application, never inferred here.

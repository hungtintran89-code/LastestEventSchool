-- Additive M05 migration. V1/V2 remain immutable.
ALTER TABLE sources ADD COLUMN external_provider_id varchar(50);
ALTER TABLE sources ADD COLUMN validated_at timestamptz;
ALTER TABLE sources ADD COLUMN config_version bigint NOT NULL DEFAULT 1 CHECK (config_version > 0);
ALTER TABLE sources ADD CONSTRAINT sources_provider_id_check CHECK
  (external_provider_id IS NULL OR (kind='FACEBOOK_PAGE' AND external_provider_id ~ '^[1-9][0-9]{0,49}$'));
CREATE UNIQUE INDEX sources_facebook_provider_id_uidx ON sources(external_provider_id)
  WHERE kind='FACEBOOK_PAGE' AND external_provider_id IS NOT NULL;

ALTER TABLE announcements ADD COLUMN publication_precision varchar(16) NOT NULL DEFAULT 'UNKNOWN';
UPDATE announcements SET publication_precision=CASE WHEN published_at IS NULL THEN 'UNKNOWN' ELSE 'SECOND' END;
ALTER TABLE announcements ADD CONSTRAINT announcements_precision_check CHECK
  ((published_at IS NULL AND publication_precision='UNKNOWN') OR
   (published_at IS NOT NULL AND publication_precision IN ('DAY','SECOND')));
ALTER TABLE announcement_revisions ADD COLUMN publication_precision varchar(16) NOT NULL DEFAULT 'UNKNOWN';
UPDATE announcement_revisions SET publication_precision=CASE WHEN published_at IS NULL THEN 'UNKNOWN' ELSE 'SECOND' END;
ALTER TABLE announcement_revisions ADD CONSTRAINT revisions_precision_check CHECK
  ((published_at IS NULL AND publication_precision='UNKNOWN') OR
   (published_at IS NOT NULL AND publication_precision IN ('DAY','SECOND')));

ALTER TABLE source_checkpoints ADD COLUMN cycle_id uuid REFERENCES crawl_runs(id);
ALTER TABLE source_checkpoints ADD COLUMN bootstrapped boolean NOT NULL DEFAULT false;
ALTER TABLE source_checkpoints ADD COLUMN scan_state jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE source_checkpoints ADD COLUMN consecutive_failures integer NOT NULL DEFAULT 0 CHECK (consecutive_failures>=0);
ALTER TABLE source_checkpoints ADD COLUMN next_attempt_at timestamptz NOT NULL DEFAULT clock_timestamp();
ALTER TABLE source_checkpoints ADD COLUMN history_scope varchar(32) NOT NULL DEFAULT 'WINDOW_ONLY' CHECK (history_scope='WINDOW_ONLY');

-- K0 and seen flags are durable for a logical recovery cycle, not a Java heap snapshot.
CREATE TABLE sync_cycle_posts (
  cycle_id uuid NOT NULL REFERENCES crawl_runs(id),
  external_id varchar(256) NOT NULL,
  was_known boolean NOT NULL,
  seen boolean NOT NULL DEFAULT false,
  PRIMARY KEY(cycle_id,external_id)
);
-- Commits atomically with a batch and its checkpoint. A surviving spool can be replayed safely.
CREATE TABLE processed_sync_batches (
  id uuid PRIMARY KEY,
  source_id uuid NOT NULL REFERENCES sources(id),
  cycle_id uuid NOT NULL REFERENCES crawl_runs(id),
  committed_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX processed_sync_batches_source_idx ON processed_sync_batches(source_id,committed_at);
CREATE INDEX source_checkpoints_due_idx ON source_checkpoints(next_attempt_at);

CREATE TABLE admin_audit_events (
  id uuid PRIMARY KEY,
  occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
  actor varchar(128) NOT NULL,
  action varchar(64) NOT NULL,
  resource_id uuid,
  detail_code varchar(64) NOT NULL CHECK (detail_code ~ '^[A-Z0-9_]{1,64}$')
);

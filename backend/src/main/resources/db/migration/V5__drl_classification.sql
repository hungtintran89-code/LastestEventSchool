ALTER TABLE announcements
  ADD COLUMN has_drl boolean,
  ADD COLUMN drl_status varchar(16) NOT NULL DEFAULT 'PENDING',
  ADD COLUMN drl_method varchar(16),
  ADD COLUMN drl_reason varchar(64),
  ADD COLUMN drl_evidence text,
  ADD COLUMN drl_rule_version varchar(64),
  ADD COLUMN drl_input_hash varchar(64),
  ADD COLUMN drl_evaluated_at timestamptz,
  ADD COLUMN drl_version bigint NOT NULL DEFAULT 0,
  ADD CONSTRAINT drl_status_valid CHECK (drl_status IN ('PENDING','CLASSIFIED','REVIEW')),
  ADD CONSTRAINT drl_method_valid CHECK (drl_method IS NULL OR drl_method IN ('RULES','ADMIN')),
  ADD CONSTRAINT drl_decision_valid CHECK (drl_status <> 'CLASSIFIED' OR has_drl IS NOT NULL),
  ADD CONSTRAINT drl_pending_valid CHECK (drl_status <> 'PENDING' OR has_drl IS NULL),
  ADD CONSTRAINT drl_hash_valid CHECK (drl_input_hash IS NULL OR drl_input_hash ~ '^[a-f0-9]{64}$'),
  ADD CONSTRAINT drl_evidence_bounded CHECK (drl_evidence IS NULL OR length(drl_evidence) <= 2000),
  ADD CONSTRAINT drl_version_valid CHECK (drl_version >= 0);

CREATE INDEX announcements_drl_feed_idx ON announcements
  ((coalesce(published_at,first_seen_at)) DESC,id DESC)
  WHERE hidden_at IS NULL AND has_drl IS TRUE AND drl_status='CLASSIFIED'
    AND drl_input_hash=content_hash;

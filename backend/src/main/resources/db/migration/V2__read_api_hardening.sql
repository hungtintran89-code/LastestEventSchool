-- M03 additive schema hardening. Never edit applied V1__notice_schema.sql.

ALTER TABLE announcements
    ADD COLUMN hidden_at timestamptz;

CREATE INDEX announcements_visible_feed_idx
    ON announcements ((coalesce(published_at, first_seen_at)) DESC, id DESC)
    WHERE hidden_at IS NULL;

CREATE INDEX announcements_visible_source_feed_idx
    ON announcements (source_id, (coalesce(published_at, first_seen_at)) DESC, id DESC)
    WHERE hidden_at IS NULL;

ALTER TABLE sources
    ADD CONSTRAINT sources_url_no_userinfo_chk
        CHECK (url !~ '^https://[^/?#]*@'),
    ADD CONSTRAINT sources_attempt_not_before_success_chk
        CHECK (last_success_at IS NULL OR last_attempt_at IS NULL OR last_attempt_at >= last_success_at);

ALTER TABLE announcements
    ADD CONSTRAINT announcements_canonical_url_no_userinfo_chk
        CHECK (canonical_url !~ '^https://[^/?#]*@');

ALTER TABLE announcement_revisions
    ADD CONSTRAINT announcement_revisions_canonical_url_no_userinfo_chk
        CHECK (canonical_url !~ '^https://[^/?#]*@');

-- M07 (D-28): Personal notification subscriptions (Telegram Chat ID & Email),
-- faculty scope bindings, double opt-in verification, and durable per-subscriber outbox.

CREATE TABLE notification_subscriptions (
  id UUID PRIMARY KEY,
  channel TEXT NOT NULL CHECK (channel IN ('TELEGRAM', 'EMAIL')),
  destination TEXT NOT NULL CHECK (length(btrim(destination)) BETWEEN 5 AND 254),
  destination_hash TEXT NOT NULL CHECK (destination_hash ~ '^[a-f0-9]{64}$'),
  scope_mode TEXT NOT NULL CHECK (scope_mode IN ('ALL', 'DRL_ONLY')),
  common_only BOOLEAN NOT NULL DEFAULT false,
  status TEXT NOT NULL CHECK (status IN ('PENDING_VERIFY', 'ACTIVE', 'UNSUBSCRIBED')),
  verify_code_hash TEXT CHECK (verify_code_hash IS NULL OR verify_code_hash ~ '^[a-f0-9]{64}$'),
  verify_token_hash TEXT CHECK (verify_token_hash IS NULL OR verify_token_hash ~ '^[a-f0-9]{64}$'),
  verify_expires_at TIMESTAMPTZ,
  verify_attempts INTEGER NOT NULL DEFAULT 0 CHECK (verify_attempts >= 0),
  unsubscribe_token TEXT NOT NULL UNIQUE CHECK (length(unsubscribe_token) BETWEEN 24 AND 128),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  activated_at TIMESTAMPTZ,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (channel, destination_hash)
);

CREATE TABLE notification_subscription_faculties (
  subscription_id UUID NOT NULL REFERENCES notification_subscriptions(id) ON DELETE CASCADE,
  faculty_id UUID NOT NULL REFERENCES faculties(id) ON DELETE CASCADE,
  PRIMARY KEY (subscription_id, faculty_id)
);

CREATE TABLE subscriber_notification_deliveries (
  id UUID PRIMARY KEY,
  subscription_id UUID NOT NULL REFERENCES notification_subscriptions(id) ON DELETE CASCADE,
  announcement_id UUID NOT NULL REFERENCES announcements(id) ON DELETE CASCADE,
  trigger_type TEXT NOT NULL CHECK (trigger_type IN ('NEW_POST', 'DRL_CONFIRMED')),
  state TEXT NOT NULL CHECK (state IN ('PENDING', 'PROCESSING', 'RETRY', 'SENT', 'UNCERTAIN', 'DEAD', 'CANCELLED')),
  attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
  lease_owner TEXT,
  lease_until TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  provider_message_id TEXT,
  sent_at TIMESTAMPTZ,
  last_error_code TEXT,
  UNIQUE (subscription_id, announcement_id),
  CHECK (
    (state = 'PROCESSING' AND lease_owner IS NOT NULL AND lease_until IS NOT NULL)
    OR (state <> 'PROCESSING' AND lease_owner IS NULL AND lease_until IS NULL)
  )
);

CREATE INDEX idx_notification_subscriptions_active
  ON notification_subscriptions (status, scope_mode, channel)
  WHERE status = 'ACTIVE';

CREATE INDEX idx_notification_subscriptions_verify_token
  ON notification_subscriptions (verify_token_hash)
  WHERE verify_token_hash IS NOT NULL;

CREATE INDEX idx_subscription_faculties_faculty
  ON notification_subscription_faculties (faculty_id, subscription_id);

CREATE INDEX idx_subscriber_deliveries_due
  ON subscriber_notification_deliveries (next_attempt_at ASC, id ASC)
  WHERE state IN ('PENDING', 'RETRY');

CREATE INDEX idx_subscriber_deliveries_processing_lease
  ON subscriber_notification_deliveries (lease_until ASC)
  WHERE state = 'PROCESSING';

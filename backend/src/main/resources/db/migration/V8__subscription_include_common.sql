-- Allow personal notification subscriptions to exclude university-wide (common)
-- sources when a subscriber chooses to follow only selected faculties or external channels.

ALTER TABLE notification_subscriptions
  ADD COLUMN include_common BOOLEAN NOT NULL DEFAULT true;

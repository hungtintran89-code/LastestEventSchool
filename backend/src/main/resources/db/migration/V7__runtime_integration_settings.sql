-- D-30: Encrypted runtime integration settings managed by Admin (Telegram Bot, Email SMTP, Gemini AI).
-- Secrets (bot token, SMTP password, AI API key) are stored ONLY as AES-256-GCM ciphertext.

CREATE TABLE runtime_integration_settings (
  setting_key varchar(64) PRIMARY KEY CHECK (setting_key ~ '^[a-z0-9._-]{3,64}$'),
  value_text text,
  is_secret boolean NOT NULL DEFAULT false,
  updated_at timestamptz NOT NULL DEFAULT now(),
  updated_by varchar(128) NOT NULL DEFAULT 'admin'
);

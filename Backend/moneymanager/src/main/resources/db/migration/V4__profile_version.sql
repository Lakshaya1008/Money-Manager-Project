-- A save made from an older copy of an account is refused, so it cannot undo a password change.
ALTER TABLE profile ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

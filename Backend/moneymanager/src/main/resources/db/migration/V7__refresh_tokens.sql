-- Only the hash is stored. A row stops working when it expires, and also when the account's
-- token_version moves on, which every password change and reset does in the same save.
CREATE TABLE refresh_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profile (id) ON DELETE CASCADE,
    token_version INTEGER NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    used_at TIMESTAMP(6)
);
CREATE INDEX idx_refresh_expires ON refresh_tokens (expires_at);
CREATE INDEX idx_refresh_profile ON refresh_tokens (profile_id);

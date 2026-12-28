-- Daily email allowances, so a restart does not hand them out again. The email or IP address in a key is hashed, not stored as text.
CREATE TABLE rate_limit (
    limit_key    VARCHAR(120) PRIMARY KEY,
    window_start BIGINT       NOT NULL,
    attempts     INT          NOT NULL
);

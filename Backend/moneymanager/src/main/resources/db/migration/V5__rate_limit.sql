-- Daily email allowances, so a restart does not hand them out again. The email or address in a key is hashed.
CREATE TABLE rate_limit (
    limit_key    VARCHAR(120) PRIMARY KEY,
    window_start BIGINT       NOT NULL,
    attempts     INT          NOT NULL
);

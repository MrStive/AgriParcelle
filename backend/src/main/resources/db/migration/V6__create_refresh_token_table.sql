CREATE TABLE t_refresh_token (
    c_id VARCHAR(36) PRIMARY KEY,
    c_user_id VARCHAR(36) NOT NULL,
    c_token_hash VARCHAR(64) NOT NULL,
    c_expires_at TIMESTAMPTZ NOT NULL,
    c_revoked BOOLEAN NOT NULL DEFAULT FALSE,
    c_created_at TIMESTAMPTZ NOT NULL,
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_refresh_token_user FOREIGN KEY (c_user_id) REFERENCES t_user (c_id)
);

CREATE UNIQUE INDEX uq_refresh_token_hash ON t_refresh_token (c_token_hash);
CREATE INDEX idx_refresh_token_user ON t_refresh_token (c_user_id);

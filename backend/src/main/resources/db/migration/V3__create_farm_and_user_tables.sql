CREATE TABLE t_farm (
    c_id VARCHAR(36) PRIMARY KEY,
    c_owner_id VARCHAR(36) NOT NULL,
    c_name VARCHAR(120) NOT NULL,
    c_description VARCHAR(500),
    c_region VARCHAR(120),
    c_city VARCHAR(120),
    c_area_ha NUMERIC(12, 4),
    c_created_at TIMESTAMPTZ NOT NULL,
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE t_user (
    c_id VARCHAR(36) PRIMARY KEY,
    c_email VARCHAR(255) NOT NULL,
    c_phone VARCHAR(32),
    c_password_hash VARCHAR(255) NOT NULL,
    c_role VARCHAR(32) NOT NULL,
    c_farm_id VARCHAR(36),
    c_created_at TIMESTAMPTZ NOT NULL,
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_user_farm FOREIGN KEY (c_farm_id) REFERENCES t_farm (c_id)
);

CREATE UNIQUE INDEX uq_user_email ON t_user (LOWER(c_email));
CREATE INDEX idx_user_farm ON t_user (c_farm_id);
CREATE INDEX idx_farm_owner ON t_farm (c_owner_id);

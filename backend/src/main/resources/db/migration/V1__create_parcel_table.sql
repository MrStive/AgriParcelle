CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE t_parcel (
    c_id VARCHAR(36) PRIMARY KEY,
    c_name VARCHAR(120) NOT NULL,
    c_crop_type VARCHAR(32) NOT NULL,
    c_status VARCHAR(32) NOT NULL,
    c_area_hectares NUMERIC(12, 4) NOT NULL CHECK (c_area_hectares > 0),
    c_boundary GEOMETRY(Polygon, 4326) NOT NULL,
    c_created_at TIMESTAMPTZ NOT NULL,
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX idx_parcel_boundary ON t_parcel USING GIST (c_boundary);
CREATE INDEX idx_parcel_active ON t_parcel (c_deleted) WHERE c_deleted = FALSE;

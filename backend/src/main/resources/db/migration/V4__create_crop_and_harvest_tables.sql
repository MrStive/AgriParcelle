CREATE TABLE t_crop (
    c_id VARCHAR(36) PRIMARY KEY,
    c_name VARCHAR(120) NOT NULL,
    c_variety VARCHAR(120),
    c_family VARCHAR(120),
    c_cycle_days INTEGER,
    c_description VARCHAR(500),
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE UNIQUE INDEX uq_crop_name_variety
    ON t_crop (LOWER(c_name), LOWER(COALESCE(c_variety, '')));

CREATE TABLE t_crop_cycle (
    c_id VARCHAR(36) PRIMARY KEY,
    c_parcel_id VARCHAR(36) NOT NULL,
    c_crop_id VARCHAR(36) NOT NULL,
    c_label VARCHAR(120),
    c_start_date DATE NOT NULL,
    c_end_date DATE,
    c_status VARCHAR(32) NOT NULL,
    c_expected_yield_kg NUMERIC(12, 3),
    c_created_at TIMESTAMPTZ NOT NULL,
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_crop_cycle_parcel FOREIGN KEY (c_parcel_id) REFERENCES t_parcel (c_id),
    CONSTRAINT fk_crop_cycle_crop FOREIGN KEY (c_crop_id) REFERENCES t_crop (c_id)
);

CREATE INDEX idx_crop_cycle_parcel ON t_crop_cycle (c_parcel_id);
CREATE INDEX idx_crop_cycle_crop ON t_crop_cycle (c_crop_id);

CREATE TABLE t_cultural_stage (
    c_id VARCHAR(36) PRIMARY KEY,
    c_crop_cycle_id VARCHAR(36) NOT NULL,
    c_name VARCHAR(120) NOT NULL,
    c_stage_order INTEGER NOT NULL,
    c_start_date DATE,
    c_end_date DATE,
    c_status VARCHAR(32) NOT NULL,
    c_notes VARCHAR(500),
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_cultural_stage_cycle FOREIGN KEY (c_crop_cycle_id) REFERENCES t_crop_cycle (c_id)
);

CREATE INDEX idx_cultural_stage_cycle ON t_cultural_stage (c_crop_cycle_id);

CREATE TABLE t_stage_input (
    c_id VARCHAR(36) PRIMARY KEY,
    c_cultural_stage_id VARCHAR(36) NOT NULL,
    c_type VARCHAR(32) NOT NULL,
    c_product_name VARCHAR(120),
    c_quantity NUMERIC(12, 3),
    c_unit VARCHAR(16),
    c_applied_at TIMESTAMPTZ,
    c_cost NUMERIC(12, 2),
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_stage_input_stage FOREIGN KEY (c_cultural_stage_id) REFERENCES t_cultural_stage (c_id)
);

CREATE INDEX idx_stage_input_stage ON t_stage_input (c_cultural_stage_id);

CREATE TABLE t_stage_photo (
    c_id VARCHAR(36) PRIMARY KEY,
    c_cultural_stage_id VARCHAR(36) NOT NULL,
    c_storage_key VARCHAR(255) NOT NULL,
    c_content_type VARCHAR(100),
    c_taken_at TIMESTAMPTZ,
    c_caption VARCHAR(255),
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_stage_photo_stage FOREIGN KEY (c_cultural_stage_id) REFERENCES t_cultural_stage (c_id)
);

CREATE INDEX idx_stage_photo_stage ON t_stage_photo (c_cultural_stage_id);

CREATE TABLE t_harvest (
    c_id VARCHAR(36) PRIMARY KEY,
    c_crop_cycle_id VARCHAR(36) NOT NULL,
    c_harvest_date DATE NOT NULL,
    c_quantity_kg NUMERIC(12, 3) NOT NULL,
    c_quality_grade VARCHAR(16),
    c_notes VARCHAR(500),
    c_created_at TIMESTAMPTZ NOT NULL,
    c_version BIGINT NOT NULL DEFAULT 0,
    c_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_harvest_cycle FOREIGN KEY (c_crop_cycle_id) REFERENCES t_crop_cycle (c_id)
);

CREATE INDEX idx_harvest_cycle ON t_harvest (c_crop_cycle_id);

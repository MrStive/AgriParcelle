-- Crop catalogue: stable business code and theoretical yield.
ALTER TABLE t_crop ADD COLUMN c_code VARCHAR(32);
ALTER TABLE t_crop ADD COLUMN c_theoretical_yield_kg_ha NUMERIC(12, 2);
ALTER TABLE t_crop
    ADD CONSTRAINT ck_crop_cycle_days_positive CHECK (c_cycle_days IS NULL OR c_cycle_days > 0);
ALTER TABLE t_crop
    ADD CONSTRAINT ck_crop_yield_positive
        CHECK (c_theoretical_yield_kg_ha IS NULL OR c_theoretical_yield_kg_ha > 0);
CREATE UNIQUE INDEX uq_crop_code ON t_crop (c_code);

-- Reference crops (average cycle in days, theoretical yield in kg/ha for the Cameroonian context).
UPDATE t_crop
SET c_code = 'MAIS', c_family = 'Poaceae', c_cycle_days = 120, c_theoretical_yield_kg_ha = 4500.00,
    c_description = 'Maïs grain, variétés améliorées de saison des pluies'
WHERE c_id = 'c1000000-0000-4000-8000-000000000001';

UPDATE t_crop
SET c_code = 'CACAO', c_family = 'Malvaceae', c_cycle_days = 365, c_theoretical_yield_kg_ha = 800.00,
    c_description = 'Cacaoyer en production, campagne annuelle (fèves sèches)'
WHERE c_id = 'c1000000-0000-4000-8000-000000000002';

UPDATE t_crop
SET c_code = 'MANIOC', c_family = 'Euphorbiaceae', c_cycle_days = 365,
    c_theoretical_yield_kg_ha = 20000.00,
    c_description = 'Manioc à haut rendement (racines fraîches)'
WHERE c_id = 'c1000000-0000-4000-8000-000000000003';

INSERT INTO t_crop
    (c_id, c_code, c_name, c_variety, c_family, c_cycle_days, c_theoretical_yield_kg_ha, c_description)
VALUES
    ('c1000000-0000-4000-8000-000000000004', 'TOMATE', 'Tomate', 'Rio Grande', 'Solanaceae', 110,
     25000.00, 'Tomate de plein champ'),
    ('c1000000-0000-4000-8000-000000000005', 'RIZ', 'Riz', 'NERICA', 'Poaceae', 130,
     4000.00, 'Riz paddy pluvial ou irrigué'),
    ('c1000000-0000-4000-8000-000000000006', 'PLANTAIN', 'Banane plantain', 'French', 'Musaceae', 420,
     15000.00, 'Bananier plantain, premier cycle de production (régimes)')
ON CONFLICT (c_id) DO NOTHING;

-- Crop cycles: variety, season, sown area and yield objective.
ALTER TABLE t_crop_cycle ADD COLUMN c_variety VARCHAR(120);
ALTER TABLE t_crop_cycle ADD COLUMN c_season VARCHAR(32);
ALTER TABLE t_crop_cycle ADD COLUMN c_sown_area_ha NUMERIC(12, 4);
ALTER TABLE t_crop_cycle ADD COLUMN c_yield_target_kg_ha NUMERIC(12, 2);
ALTER TABLE t_crop_cycle
    ADD CONSTRAINT ck_crop_cycle_sown_area_positive CHECK (c_sown_area_ha IS NULL OR c_sown_area_ha > 0);
ALTER TABLE t_crop_cycle
    ADD CONSTRAINT ck_crop_cycle_yield_target_positive
        CHECK (c_yield_target_kg_ha IS NULL OR c_yield_target_kg_ha >= 0);

-- Cultural stages: template code, intervention date, labour and cost.
ALTER TABLE t_cultural_stage ADD COLUMN c_code VARCHAR(8);
ALTER TABLE t_cultural_stage ADD COLUMN c_performed_date DATE;
ALTER TABLE t_cultural_stage ADD COLUMN c_labor_person_days NUMERIC(8, 2);
ALTER TABLE t_cultural_stage ADD COLUMN c_cost NUMERIC(12, 2);
ALTER TABLE t_cultural_stage
    ADD CONSTRAINT ck_cultural_stage_labor_positive
        CHECK (c_labor_person_days IS NULL OR c_labor_person_days >= 0);
ALTER TABLE t_cultural_stage
    ADD CONSTRAINT ck_cultural_stage_cost_positive CHECK (c_cost IS NULL OR c_cost >= 0);
ALTER TABLE t_cultural_stage
    ADD CONSTRAINT ck_cultural_stage_dates
        CHECK (c_start_date IS NULL OR c_end_date IS NULL OR c_end_date >= c_start_date);

CREATE INDEX idx_cultural_stage_due
    ON t_cultural_stage (c_end_date)
    WHERE c_deleted = FALSE AND c_status IN ('PENDING', 'IN_PROGRESS');

ALTER TABLE t_stage_input
    ADD CONSTRAINT ck_stage_input_quantity_positive CHECK (c_quantity IS NULL OR c_quantity >= 0);
ALTER TABLE t_stage_input
    ADD CONSTRAINT ck_stage_input_cost_positive CHECK (c_cost IS NULL OR c_cost >= 0);

-- Stage photos: GPS metadata, size and upload timestamp.
ALTER TABLE t_stage_photo ADD COLUMN c_latitude DOUBLE PRECISION;
ALTER TABLE t_stage_photo ADD COLUMN c_longitude DOUBLE PRECISION;
ALTER TABLE t_stage_photo ADD COLUMN c_size_bytes BIGINT;
ALTER TABLE t_stage_photo ADD COLUMN c_original_filename VARCHAR(255);
ALTER TABLE t_stage_photo ADD COLUMN c_uploaded_at TIMESTAMPTZ;
ALTER TABLE t_stage_photo
    ADD CONSTRAINT ck_stage_photo_latitude CHECK (c_latitude IS NULL OR c_latitude BETWEEN -90 AND 90);
ALTER TABLE t_stage_photo
    ADD CONSTRAINT ck_stage_photo_longitude
        CHECK (c_longitude IS NULL OR c_longitude BETWEEN -180 AND 180);
ALTER TABLE t_stage_photo
    ADD CONSTRAINT ck_stage_photo_size CHECK (c_size_bytes IS NULL OR c_size_bytes > 0);

-- Demo tenants, users (password: Password123!), reference crops and one complete
-- crop cycle so the API and the web client have meaningful data to display.

INSERT INTO t_farm (c_id, c_owner_id, c_name, c_description, c_region, c_city, c_area_ha, c_created_at)
VALUES
    (
        'f1000000-0000-4000-8000-000000000001',
        'a1000000-0000-4000-8000-000000000001',
        'Exploitation Manguier',
        'Exploitation de démonstration autour de Yaoundé',
        'Centre',
        'Yaoundé',
        456.7500,
        NOW()
    ),
    (
        'f2000000-0000-4000-8000-000000000002',
        'a2000000-0000-4000-8000-000000000001',
        'Exploitation Nkolbisson',
        'Deuxième exploitation, isolée du premier tenant',
        'Centre',
        'Nkolbisson',
        142.2500,
        NOW()
    )
ON CONFLICT (c_id) DO NOTHING;

INSERT INTO t_user (c_id, c_email, c_phone, c_password_hash, c_role, c_farm_id, c_created_at)
VALUES
    (
        'a1000000-0000-4000-8000-000000000001',
        'exploitant@agriparcelle.cm',
        '+237600000001',
        '$argon2id$v=19$m=4096,t=3,p=1$qPmq6wNmyme8PSdaAW8Wzw$Ra27d4+VIvHQc5dUq5uspWLiXDyP41YRBcbEl8iZyDQ',
        'EXPLOITANT',
        'f1000000-0000-4000-8000-000000000001',
        NOW()
    ),
    (
        'a1000000-0000-4000-8000-000000000002',
        'agronome@agriparcelle.cm',
        '+237600000002',
        '$argon2id$v=19$m=4096,t=3,p=1$qPmq6wNmyme8PSdaAW8Wzw$Ra27d4+VIvHQc5dUq5uspWLiXDyP41YRBcbEl8iZyDQ',
        'AGRONOME',
        'f1000000-0000-4000-8000-000000000001',
        NOW()
    ),
    (
        'a1000000-0000-4000-8000-000000000003',
        'superviseur@agriparcelle.cm',
        '+237600000003',
        '$argon2id$v=19$m=4096,t=3,p=1$qPmq6wNmyme8PSdaAW8Wzw$Ra27d4+VIvHQc5dUq5uspWLiXDyP41YRBcbEl8iZyDQ',
        'SUPERVISEUR',
        'f1000000-0000-4000-8000-000000000001',
        NOW()
    ),
    (
        'a1000000-0000-4000-8000-000000000004',
        'admin@agriparcelle.cm',
        '+237600000004',
        '$argon2id$v=19$m=4096,t=3,p=1$qPmq6wNmyme8PSdaAW8Wzw$Ra27d4+VIvHQc5dUq5uspWLiXDyP41YRBcbEl8iZyDQ',
        'ADMIN',
        'f1000000-0000-4000-8000-000000000001',
        NOW()
    ),
    (
        'a2000000-0000-4000-8000-000000000001',
        'exploitant2@agriparcelle.cm',
        '+237600000005',
        '$argon2id$v=19$m=4096,t=3,p=1$qPmq6wNmyme8PSdaAW8Wzw$Ra27d4+VIvHQc5dUq5uspWLiXDyP41YRBcbEl8iZyDQ',
        'EXPLOITANT',
        'f2000000-0000-4000-8000-000000000002',
        NOW()
    )
ON CONFLICT (c_id) DO NOTHING;

INSERT INTO t_crop (c_id, c_name, c_variety, c_family, c_cycle_days, c_description)
VALUES
    (
        'c1000000-0000-4000-8000-000000000001',
        'Maïs',
        'Jaune',
        'Poaceae',
        120,
        'Maïs jaune de saison des pluies'
    ),
    (
        'c1000000-0000-4000-8000-000000000002',
        'Cacao',
        'Forastero',
        'Malvaceae',
        365,
        'Cacao de plantation'
    ),
    (
        'c1000000-0000-4000-8000-000000000003',
        'Manioc',
        'Amélioré',
        'Euphorbiaceae',
        300,
        'Manioc à haut rendement'
    )
ON CONFLICT (c_id) DO NOTHING;

-- Attach the demo parcels to the first tenant and complete the new columns.
UPDATE t_parcel
SET c_farm_id = 'f1000000-0000-4000-8000-000000000001',
    c_perimeter_m = 5960.00,
    c_soil_type = 'FERRALSOL'
WHERE c_id = '6f1f6f6e-9f3e-4f0e-9f5a-1c2b3d4e5f60';

UPDATE t_parcel
SET c_farm_id = 'f1000000-0000-4000-8000-000000000001',
    c_perimeter_m = 5320.00,
    c_soil_type = 'FERRALSOL'
WHERE c_id = '7a2e7a7f-8b4d-4a1e-8a6b-2d3c4e5f6071';

UPDATE t_parcel
SET c_farm_id = 'f1000000-0000-4000-8000-000000000001',
    c_perimeter_m = 2640.00,
    c_soil_type = 'HYDROMORPHIC'
WHERE c_id = '8b3f8b80-9c5e-4b2f-9b7c-3e4d5f607182';

-- Any parcel created before the tenant column existed belongs to the demo farm.
UPDATE t_parcel SET c_farm_id = 'f1000000-0000-4000-8000-000000000001' WHERE c_farm_id IS NULL;

ALTER TABLE t_parcel ALTER COLUMN c_farm_id SET NOT NULL;
ALTER TABLE t_parcel
    ADD CONSTRAINT fk_parcel_farm FOREIGN KEY (c_farm_id) REFERENCES t_farm (c_id);

INSERT INTO t_crop_cycle
    (c_id, c_parcel_id, c_crop_id, c_label, c_start_date, c_end_date, c_status,
     c_expected_yield_kg, c_created_at)
VALUES
    (
        'd1000000-0000-4000-8000-000000000001',
        '6f1f6f6e-9f3e-4f0e-9f5a-1c2b3d4e5f60',
        'c1000000-0000-4000-8000-000000000001',
        'Campagne maïs 2026',
        DATE '2026-03-01',
        DATE '2026-07-15',
        'IN_PROGRESS',
        4500.000,
        NOW()
    )
ON CONFLICT (c_id) DO NOTHING;

INSERT INTO t_cultural_stage
    (c_id, c_crop_cycle_id, c_name, c_stage_order, c_start_date, c_end_date, c_status, c_notes)
VALUES
    (
        'e1000000-0000-4000-8000-000000000001',
        'd1000000-0000-4000-8000-000000000001',
        'Semis',
        1,
        DATE '2026-03-01',
        DATE '2026-03-10',
        'COMPLETED',
        'Semis mécanisé sur sol préparé'
    ),
    (
        'e1000000-0000-4000-8000-000000000002',
        'd1000000-0000-4000-8000-000000000001',
        'Croissance',
        2,
        DATE '2026-03-11',
        DATE '2026-05-31',
        'IN_PROGRESS',
        'Suivi hebdomadaire de la croissance'
    )
ON CONFLICT (c_id) DO NOTHING;

INSERT INTO t_stage_input
    (c_id, c_cultural_stage_id, c_type, c_product_name, c_quantity, c_unit, c_applied_at, c_cost)
VALUES
    (
        'e2000000-0000-4000-8000-000000000001',
        'e1000000-0000-4000-8000-000000000001',
        'SEED',
        'Maïs Jaune certifié',
        25.000,
        'kg',
        TIMESTAMPTZ '2026-03-01 07:00:00+01',
        75000.00
    ),
    (
        'e2000000-0000-4000-8000-000000000002',
        'e1000000-0000-4000-8000-000000000002',
        'FERTILIZER',
        'NPK 20-10-10',
        150.000,
        'kg',
        TIMESTAMPTZ '2026-04-02 08:30:00+01',
        120000.00
    )
ON CONFLICT (c_id) DO NOTHING;

INSERT INTO t_stage_photo
    (c_id, c_cultural_stage_id, c_storage_key, c_content_type, c_taken_at, c_caption)
VALUES
    (
        'e3000000-0000-4000-8000-000000000001',
        'e1000000-0000-4000-8000-000000000002',
        'parcels/6f1f6f6e/croissance-2026-04-02.jpg',
        'image/jpeg',
        TIMESTAMPTZ '2026-04-02 09:15:00+01',
        'Levée homogène du maïs'
    )
ON CONFLICT (c_id) DO NOTHING;

INSERT INTO t_harvest
    (c_id, c_crop_cycle_id, c_harvest_date, c_quantity_kg, c_quality_grade, c_notes, c_created_at)
VALUES
    (
        'e4000000-0000-4000-8000-000000000001',
        'd1000000-0000-4000-8000-000000000001',
        DATE '2026-07-10',
        1200.500,
        'A',
        'Récolte partielle, première parcelle',
        NOW()
    )
ON CONFLICT (c_id) DO NOTHING;

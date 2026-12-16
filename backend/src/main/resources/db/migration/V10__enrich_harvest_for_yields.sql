ALTER TABLE t_harvest
    ADD COLUMN c_sorting_loss_kg NUMERIC(12, 3) NOT NULL DEFAULT 0.000;
ALTER TABLE t_harvest
    ADD COLUMN c_net_weight_kg NUMERIC(12, 3);

UPDATE t_harvest
SET c_net_weight_kg = c_quantity_kg - c_sorting_loss_kg
WHERE c_net_weight_kg IS NULL;

ALTER TABLE t_harvest
    ALTER COLUMN c_net_weight_kg SET NOT NULL;

ALTER TABLE t_harvest
    ADD CONSTRAINT ck_harvest_gross_positive CHECK (c_quantity_kg > 0);
ALTER TABLE t_harvest
    ADD CONSTRAINT ck_harvest_loss_bounds
        CHECK (c_sorting_loss_kg >= 0 AND c_sorting_loss_kg <= c_quantity_kg);
ALTER TABLE t_harvest
    ADD CONSTRAINT ck_harvest_net_formula
        CHECK (c_net_weight_kg = c_quantity_kg - c_sorting_loss_kg);

-- Backfill demo cycle sown area and yield target from its parcel and crop if null.
UPDATE t_crop_cycle cc
SET c_sown_area_ha = p.c_area_hectares
FROM t_parcel p
WHERE cc.c_parcel_id = p.c_id
  AND cc.c_sown_area_ha IS NULL;

UPDATE t_crop_cycle cc
SET c_yield_target_kg_ha = cr.c_theoretical_yield_kg_ha,
    c_variety = COALESCE(cc.c_variety, cr.c_variety),
    c_season = COALESCE(cc.c_season, 'CAMPAGNE_2026')
FROM t_crop cr
WHERE cc.c_crop_id = cr.c_id
  AND cc.c_yield_target_kg_ha IS NULL;

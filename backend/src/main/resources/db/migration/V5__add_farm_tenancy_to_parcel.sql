ALTER TABLE t_parcel ADD COLUMN c_farm_id VARCHAR(36);
ALTER TABLE t_parcel ADD COLUMN c_perimeter_m NUMERIC(14, 2);
ALTER TABLE t_parcel ADD COLUMN c_soil_type VARCHAR(32);

CREATE INDEX idx_parcel_farm ON t_parcel (c_farm_id);

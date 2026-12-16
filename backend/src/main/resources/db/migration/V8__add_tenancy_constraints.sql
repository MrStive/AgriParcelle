-- Cross-table constraints that can only be created once both tables exist.
ALTER TABLE t_farm
    ADD CONSTRAINT fk_farm_owner FOREIGN KEY (c_owner_id) REFERENCES t_user (c_id);

CREATE INDEX idx_parcel_farm_active
    ON t_parcel (c_farm_id)
    WHERE c_deleted = FALSE;

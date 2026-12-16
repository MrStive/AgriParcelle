ALTER TABLE t_user
    ADD COLUMN c_full_name VARCHAR(120);

CREATE UNIQUE INDEX uq_user_phone
    ON t_user (c_phone)
    WHERE c_phone IS NOT NULL AND c_deleted = FALSE;

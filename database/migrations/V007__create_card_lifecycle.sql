ALTER TABLE cards
    DROP CHECK chk_cards_status,
    DROP CHECK chk_cards_revocation,
    DROP INDEX uq_cards_student,
    ADD COLUMN must_change_pin BOOLEAN NOT NULL DEFAULT FALSE AFTER status,
    ADD COLUMN activated_at TIMESTAMP(6) NULL AFTER issued_at,
    ADD COLUMN failed_at TIMESTAMP(6) NULL AFTER activated_at,
    ADD COLUMN failure_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL AFTER failed_at,
    ADD COLUMN replaced_card_id BIGINT UNSIGNED NULL AFTER failure_code,
    ADD COLUMN issued_by_user_id BIGINT UNSIGNED NULL AFTER replaced_card_id,
    ADD COLUMN current_student_id BIGINT UNSIGNED
        GENERATED ALWAYS AS (
            CASE WHEN status IN ('ACTIVE', 'BLOCKED') THEN student_id ELSE NULL END
        ) STORED,
    ADD CONSTRAINT fk_cards_replaced_card
        FOREIGN KEY (replaced_card_id) REFERENCES cards (id),
    ADD CONSTRAINT fk_cards_issued_by
        FOREIGN KEY (issued_by_user_id) REFERENCES users (id),
    ADD CONSTRAINT uq_cards_current_student UNIQUE (current_student_id),
    ADD CONSTRAINT chk_cards_status
        CHECK (status IN ('PENDING', 'ACTIVE', 'BLOCKED', 'REVOKED', 'FAILED')),
    ADD CONSTRAINT chk_cards_revocation
        CHECK ((status = 'REVOKED' AND revoked_at IS NOT NULL)
            OR (status <> 'REVOKED' AND revoked_at IS NULL)),
    ADD CONSTRAINT chk_cards_failure
        CHECK ((status = 'FAILED' AND failed_at IS NOT NULL)
            OR (status <> 'FAILED' AND failed_at IS NULL));

UPDATE cards
SET activated_at = issued_at
WHERE status IN ('ACTIVE', 'BLOCKED');

ALTER TABLE trusted_card_keys
    DROP CHECK chk_card_rsa_keys_status,
    ADD CONSTRAINT chk_card_rsa_keys_status
        CHECK (key_status IN ('PENDING', 'ACTIVE', 'REVOKED', 'FAILED'));


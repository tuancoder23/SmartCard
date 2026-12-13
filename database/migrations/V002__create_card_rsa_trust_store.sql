CREATE TABLE card_rsa_keys (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    card_id BINARY(8) NOT NULL,
    key_version SMALLINT UNSIGNED NOT NULL DEFAULT 1,
    rsa_modulus VARBINARY(256) NOT NULL,
    rsa_exponent VARBINARY(8) NOT NULL,
    public_key_fingerprint BINARY(32) NOT NULL,
    key_status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    enrolled_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    revoked_at TIMESTAMP(6) NULL,
    CONSTRAINT pk_card_rsa_keys PRIMARY KEY (id),
    CONSTRAINT uq_card_rsa_keys_card_id UNIQUE (card_id),
    CONSTRAINT uq_card_rsa_keys_fingerprint UNIQUE (public_key_fingerprint),
    CONSTRAINT chk_card_rsa_keys_status
        CHECK (key_status IN ('ACTIVE', 'REVOKED')),
    CONSTRAINT chk_card_rsa_keys_material
        CHECK (OCTET_LENGTH(rsa_modulus) = 256
            AND OCTET_LENGTH(rsa_exponent) = 3)
) ENGINE = InnoDB;

CREATE TABLE card_auth_audit (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    rsa_key_id BIGINT UNSIGNED NULL,
    observed_fingerprint BINARY(32) NOT NULL,
    attempted_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    result VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    failure_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    reader_name VARCHAR(255) NULL,
    correlation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    CONSTRAINT pk_card_auth_audit PRIMARY KEY (id),
    CONSTRAINT fk_card_auth_audit_rsa_key
        FOREIGN KEY (rsa_key_id) REFERENCES card_rsa_keys (id),
    CONSTRAINT uq_card_auth_audit_correlation UNIQUE (correlation_id),
    CONSTRAINT chk_card_auth_audit_result
        CHECK (result IN ('SUCCESS', 'REJECTED')),
    INDEX ix_card_auth_audit_key_time (rsa_key_id, attempted_at),
    INDEX ix_card_auth_audit_fingerprint_time
        (observed_fingerprint, attempted_at)
) ENGINE = InnoDB;

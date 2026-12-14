CREATE TABLE security_audit (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    actor_user_id BIGINT UNSIGNED NULL,
    attempted_username VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    event_type VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    outcome VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    reason_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    target_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
    target_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    details VARCHAR(500) NULL,
    occurred_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    correlation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    CONSTRAINT pk_security_audit PRIMARY KEY (id),
    CONSTRAINT fk_security_audit_actor
        FOREIGN KEY (actor_user_id) REFERENCES users (id),
    CONSTRAINT uq_security_audit_correlation UNIQUE (correlation_id),
    CONSTRAINT chk_security_audit_outcome
        CHECK (outcome IN ('SUCCESS', 'REJECTED', 'FAILURE')),
    INDEX ix_security_audit_actor_time (actor_user_id, occurred_at),
    INDEX ix_security_audit_event_time (event_type, occurred_at),
    INDEX ix_security_audit_username_time (attempted_username, occurred_at)
) ENGINE = InnoDB;


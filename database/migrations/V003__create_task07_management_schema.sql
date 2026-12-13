CREATE TABLE students (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    student_code VARCHAR(14) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    full_name VARCHAR(100) NULL,
    birth_date DATE NULL,
    class_name VARCHAR(50) NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_students PRIMARY KEY (id),
    CONSTRAINT uq_students_code UNIQUE (student_code),
    CONSTRAINT chk_students_code
        CHECK (student_code REGEXP '^SV[0-9]{5,12}$'),
    CONSTRAINT chk_students_status
        CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE = InnoDB;

CREATE TABLE cards (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    card_uid BINARY(8) NOT NULL,
    student_id BIGINT UNSIGNED NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    issued_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    revoked_at TIMESTAMP(6) NULL,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_cards PRIMARY KEY (id),
    CONSTRAINT uq_cards_uid UNIQUE (card_uid),
    CONSTRAINT uq_cards_student UNIQUE (student_id),
    CONSTRAINT fk_cards_student
        FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT chk_cards_status
        CHECK (status IN ('ACTIVE', 'BLOCKED', 'REVOKED')),
    CONSTRAINT chk_cards_revocation
        CHECK ((status = 'REVOKED' AND revoked_at IS NOT NULL)
            OR (status <> 'REVOKED' AND revoked_at IS NULL)),
    INDEX ix_cards_status (status)
) ENGINE = InnoDB;

CREATE TABLE equipment (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    equipment_code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    equipment_name VARCHAR(120) NOT NULL,
    category VARCHAR(80) NOT NULL,
    description VARCHAR(500) NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'AVAILABLE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_equipment PRIMARY KEY (id),
    CONSTRAINT uq_equipment_code UNIQUE (equipment_code),
    CONSTRAINT chk_equipment_status
        CHECK (status IN ('AVAILABLE', 'BORROWED', 'MAINTENANCE', 'RETIRED')),
    INDEX ix_equipment_status_category (status, category)
) ENGINE = InnoDB;

CREATE TABLE users (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    password_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    role VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'STAFF', 'STUDENT')),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE = InnoDB;

CREATE TABLE loans (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    loan_code CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    student_id BIGINT UNSIGNED NOT NULL,
    card_id BIGINT UNSIGNED NULL,
    handled_by_user_id BIGINT UNSIGNED NOT NULL,
    borrowed_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    due_at TIMESTAMP(6) NULL,
    returned_at TIMESTAMP(6) NULL,
    status VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'BORROWED',
    note VARCHAR(500) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_loans PRIMARY KEY (id),
    CONSTRAINT uq_loans_code UNIQUE (loan_code),
    CONSTRAINT fk_loans_student
        FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_loans_card
        FOREIGN KEY (card_id) REFERENCES cards (id),
    CONSTRAINT fk_loans_handler
        FOREIGN KEY (handled_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_loans_status
        CHECK (status IN ('BORROWED', 'PARTIALLY_RETURNED', 'RETURNED')),
    CONSTRAINT chk_loans_dates
        CHECK ((due_at IS NULL OR due_at >= borrowed_at)
            AND (returned_at IS NULL OR returned_at >= borrowed_at)),
    INDEX ix_loans_student_time (student_id, borrowed_at),
    INDEX ix_loans_status_due (status, due_at)
) ENGINE = InnoDB;

CREATE TABLE loan_items (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    loan_id BIGINT UNSIGNED NOT NULL,
    equipment_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'BORROWED',
    returned_at TIMESTAMP(6) NULL,
    return_note VARCHAR(500) NULL,
    CONSTRAINT pk_loan_items PRIMARY KEY (id),
    CONSTRAINT uq_loan_items_loan_equipment UNIQUE (loan_id, equipment_id),
    CONSTRAINT fk_loan_items_loan
        FOREIGN KEY (loan_id) REFERENCES loans (id),
    CONSTRAINT fk_loan_items_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment (id),
    CONSTRAINT chk_loan_items_status
        CHECK (status IN ('BORROWED', 'RETURNED')),
    CONSTRAINT chk_loan_items_return
        CHECK ((status = 'RETURNED' AND returned_at IS NOT NULL)
            OR (status = 'BORROWED' AND returned_at IS NULL)),
    INDEX ix_loan_items_equipment_status (equipment_id, status)
) ENGINE = InnoDB;

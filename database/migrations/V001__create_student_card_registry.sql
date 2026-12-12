CREATE TABLE student_card_registry (
    student_id VARCHAR(14) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    card_id BINARY(8) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_student_card_registry PRIMARY KEY (student_id),
    CONSTRAINT uq_student_card_registry_card_id UNIQUE (card_id),
    CONSTRAINT chk_student_card_registry_student_id
        CHECK (student_id REGEXP '^SV[0-9]{5,12}$')
) ENGINE = InnoDB;

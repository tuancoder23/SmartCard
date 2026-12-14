ALTER TABLE users
    ADD COLUMN student_id BIGINT UNSIGNED NULL AFTER id,
    ADD CONSTRAINT fk_users_student
        FOREIGN KEY (student_id) REFERENCES students (id),
    ADD CONSTRAINT uq_users_student UNIQUE (student_id);


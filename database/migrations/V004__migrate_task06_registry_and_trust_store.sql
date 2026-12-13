INSERT INTO students (student_code, status)
SELECT registry.student_id, 'ACTIVE'
FROM student_card_registry registry
LEFT JOIN students student ON student.student_code = registry.student_id
WHERE student.id IS NULL;

INSERT INTO cards (card_uid, student_id, status)
SELECT registry.card_id, student.id, 'ACTIVE'
FROM student_card_registry registry
JOIN students student ON student.student_code = registry.student_id
LEFT JOIN cards card ON card.card_uid = registry.card_id
WHERE card.id IS NULL;

INSERT INTO cards (card_uid, student_id, status)
SELECT rsa.card_id, NULL, 'ACTIVE'
FROM card_rsa_keys rsa
LEFT JOIN cards card ON card.card_uid = rsa.card_id
WHERE card.id IS NULL;

ALTER TABLE card_auth_audit
    DROP FOREIGN KEY fk_card_auth_audit_rsa_key;

RENAME TABLE card_rsa_keys TO trusted_card_keys;

ALTER TABLE trusted_card_keys
    ADD CONSTRAINT fk_trusted_card_keys_card
        FOREIGN KEY (card_id) REFERENCES cards (card_uid);

ALTER TABLE card_auth_audit
    ADD CONSTRAINT fk_card_auth_audit_trusted_key
        FOREIGN KEY (rsa_key_id) REFERENCES trusted_card_keys (id);

DROP TABLE student_card_registry;

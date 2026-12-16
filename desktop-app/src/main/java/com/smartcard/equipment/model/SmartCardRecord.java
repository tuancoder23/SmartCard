package com.smartcard.equipment.model;

import java.time.LocalDateTime;

/** Read-only lifecycle projection; card identifiers are rendered as hex, never mutable bytes. */
public record SmartCardRecord(
        long id,
        String cardIdHex,
        Long studentId,
        String studentCode,
        String studentName,
        String status,
        boolean mustChangePin,
        String fingerprintHex,
        LocalDateTime issuedAt,
        LocalDateTime activatedAt,
        LocalDateTime revokedAt,
        Long replacedCardId) {
}

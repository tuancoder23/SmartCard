package com.smartcard.equipment.model;

/** Internal authentication projection. Do not expose this object to JavaFX controls. */
public record UserCredential(
        long id,
        Long studentId,
        String studentCode,
        String username,
        String displayName,
        String role,
        String status,
        String passwordHash) {
}


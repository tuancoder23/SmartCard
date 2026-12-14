package com.smartcard.equipment.security;

public record AuthenticatedUser(
        long id,
        String username,
        String displayName,
        Role role,
        Long studentId,
        String studentCode) {
}


package com.smartcard.equipment.model;

/** Non-secret user account projection; password hashes never leave the repository. */
public record UserAccount(
        Long id,
        String username,
        String displayName,
        String role,
        String status) {
}

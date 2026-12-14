package com.smartcard.equipment.model;

/** Non-secret user account projection; password hashes never leave the repository. */
public record UserAccount(
        Long id,
        Long studentId,
        String username,
        String displayName,
        String role,
        String status,
        String studentCode) {

    public UserAccount(
            Long id,
            String username,
            String displayName,
            String role,
            String status) {
        this(id, null, username, displayName, role, status, null);
    }
}

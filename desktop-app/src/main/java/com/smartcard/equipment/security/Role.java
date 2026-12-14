package com.smartcard.equipment.security;

public enum Role {
    ADMIN,
    STAFF,
    STUDENT;

    public static Role parse(String value) {
        return Role.valueOf(value);
    }
}


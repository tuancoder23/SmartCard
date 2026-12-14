package com.smartcard.equipment.security;

import com.smartcard.equipment.database.DatabaseAccessException;

public final class AccessDeniedException extends DatabaseAccessException {
    public AccessDeniedException(String message) {
        super(message);
    }
}


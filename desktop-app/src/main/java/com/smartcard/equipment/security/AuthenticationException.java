package com.smartcard.equipment.security;

import com.smartcard.equipment.database.DatabaseAccessException;

public final class AuthenticationException extends DatabaseAccessException {
    private final String reasonCode;

    public AuthenticationException(String reasonCode, String message) {
        super(message);
        this.reasonCode = reasonCode;
    }

    public String getReasonCode() { return reasonCode; }
}


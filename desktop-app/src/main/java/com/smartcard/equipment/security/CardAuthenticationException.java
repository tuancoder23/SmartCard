package com.smartcard.equipment.security;

/** A card identity could not be trusted or its challenge signature was invalid. */
public final class CardAuthenticationException extends Exception {

    private final String failureCode;

    public CardAuthenticationException(String failureCode, String message) {
        super(message);
        this.failureCode = failureCode;
    }

    public CardAuthenticationException(
            String failureCode,
            String message,
            Throwable cause) {
        super(message, cause);
        this.failureCode = failureCode;
    }

    public String getFailureCode() {
        return failureCode;
    }
}

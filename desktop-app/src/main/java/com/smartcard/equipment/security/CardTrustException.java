package com.smartcard.equipment.security;

/** Database/trust-store failure that must fail card authentication closed. */
public final class CardTrustException extends Exception {

    public CardTrustException(String message) {
        super(message);
    }

    public CardTrustException(String message, Throwable cause) {
        super(message, cause);
    }
}

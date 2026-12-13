package com.smartcard.equipment.security;

/** Successful RSA challenge-response result safe for presentation. */
public final class CardAuthenticationResult {

    private final String fingerprintHex;

    CardAuthenticationResult(String fingerprintHex) {
        this.fingerprintHex = fingerprintHex;
    }

    public String getFingerprintHex() {
        return fingerprintHex;
    }
}

package com.smartcard.equipment.security;

/** Successful RSA challenge-response result safe for presentation. */
public final class CardAuthenticationResult {

    private final String fingerprintHex;
    private final byte[] cardId;

    CardAuthenticationResult(String fingerprintHex, byte[] cardId) {
        this.fingerprintHex = fingerprintHex;
        this.cardId = cardId.clone();
    }

    public String getFingerprintHex() {
        return fingerprintHex;
    }

    public byte[] getCardId() { return cardId.clone(); }
}

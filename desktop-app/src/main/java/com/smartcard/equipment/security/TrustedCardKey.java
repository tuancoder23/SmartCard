package com.smartcard.equipment.security;

import java.util.Arrays;

/** Public RSA identity enrolled by an authorized issuance workflow. */
public final class TrustedCardKey {

    private final long id;
    private final byte[] cardId;
    private final byte[] modulus;
    private final byte[] exponent;
    private final byte[] fingerprint;
    private final String status;

    public TrustedCardKey(
            long id,
            byte[] cardId,
            byte[] modulus,
            byte[] exponent,
            byte[] fingerprint,
            String status) {
        this.id = id;
        this.cardId = Arrays.copyOf(cardId, cardId.length);
        this.modulus = Arrays.copyOf(modulus, modulus.length);
        this.exponent = Arrays.copyOf(exponent, exponent.length);
        this.fingerprint = Arrays.copyOf(fingerprint, fingerprint.length);
        this.status = status;
    }

    public long getId() {
        return id;
    }

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }

    public boolean matches(RsaCardIdentity identity) {
        return Arrays.equals(cardId, identity.getCardId())
                && Arrays.equals(modulus, identity.getModulus())
                && Arrays.equals(exponent, identity.getExponent())
                && Arrays.equals(fingerprint, identity.getFingerprint());
    }
}

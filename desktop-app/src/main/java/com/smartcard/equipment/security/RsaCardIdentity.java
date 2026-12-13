package com.smartcard.equipment.security;

import com.smartcard.equipment.card.ApduCommands;
import com.smartcard.equipment.card.CardService;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;

/** Validated card ID and RSA-2048 public key returned by the applet. */
public final class RsaCardIdentity {

    public static final int KEY_INFO_BYTES = 6;
    public static final int FINGERPRINT_BYTES = 32;
    private static final byte[] REQUIRED_EXPONENT = new byte[] {
        (byte) 0x01, (byte) 0x00, (byte) 0x01
    };

    private final byte[] cardId;
    private final byte[] modulus;
    private final byte[] exponent;
    private final PublicKey publicKey;
    private final byte[] fingerprint;

    private RsaCardIdentity(
            byte[] cardId,
            byte[] modulus,
            byte[] exponent,
            PublicKey publicKey,
            byte[] fingerprint) {
        this.cardId = Arrays.copyOf(cardId, cardId.length);
        this.modulus = Arrays.copyOf(modulus, modulus.length);
        this.exponent = Arrays.copyOf(exponent, exponent.length);
        this.publicKey = publicKey;
        this.fingerprint = Arrays.copyOf(fingerprint, fingerprint.length);
    }

    public static RsaCardIdentity create(
            byte[] keyInfo,
            byte[] cardId,
            byte[] modulus,
            byte[] exponent) throws GeneralSecurityException {
        if (keyInfo == null || keyInfo.length != KEY_INFO_BYTES
                || keyInfo[0] != (byte) 0x01
                || keyInfo[1] != (byte) 0x01
                || keyInfo[2] != (byte) 0x01
                || keyInfo[3] != (byte) 0x08
                || keyInfo[4] != (byte) 0x00
                || keyInfo[5] != (byte) REQUIRED_EXPONENT.length) {
            throw new GeneralSecurityException("Thông tin RSA của thẻ không đúng protocol v1.");
        }
        if (cardId == null || cardId.length != 8) {
            throw new GeneralSecurityException("Card ID phải có đúng 8 byte.");
        }
        if (modulus == null
                || modulus.length != ApduCommands.RSA_MODULUS_BYTES
                || (modulus[0] & 0x80) == 0) {
            throw new GeneralSecurityException("Modulus không phải RSA-2048 chuẩn hóa.");
        }
        if (!Arrays.equals(exponent, REQUIRED_EXPONENT)) {
            throw new GeneralSecurityException("RSA exponent phải là 65537.");
        }

        KeyFactory factory = KeyFactory.getInstance("RSA");
        PublicKey publicKey = factory.generatePublic(new RSAPublicKeySpec(
                new BigInteger(1, modulus),
                new BigInteger(1, exponent)));
        byte[] fingerprint = MessageDigest.getInstance("SHA-256")
                .digest(publicKey.getEncoded());
        return new RsaCardIdentity(cardId, modulus, exponent, publicKey, fingerprint);
    }

    public byte[] getCardId() {
        return Arrays.copyOf(cardId, cardId.length);
    }

    public byte[] getModulus() {
        return Arrays.copyOf(modulus, modulus.length);
    }

    public byte[] getExponent() {
        return Arrays.copyOf(exponent, exponent.length);
    }

    public byte[] getFingerprint() {
        return Arrays.copyOf(fingerprint, fingerprint.length);
    }

    PublicKey getPublicKey() {
        return publicKey;
    }

    public String getFingerprintHex() {
        return CardService.toHex(fingerprint);
    }
}

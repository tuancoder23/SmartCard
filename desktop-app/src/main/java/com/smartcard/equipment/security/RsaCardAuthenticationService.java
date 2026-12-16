package com.smartcard.equipment.security;

import com.smartcard.equipment.card.ApduCommands;
import com.smartcard.equipment.card.ApduResponse;
import com.smartcard.equipment.card.CardOperationException;
import com.smartcard.equipment.card.CardTransport;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.Signature;
import java.util.Arrays;

/** Performs trusted RSA challenge-response without logging authentication material. */
public final class RsaCardAuthenticationService {

    private static final byte[] SIGNING_DOMAIN =
            "SC-AUTH1".getBytes(StandardCharsets.US_ASCII);
    private static final byte PROTOCOL_VERSION = (byte) 0x01;

    private final CardTrustStore trustStore;
    private final SecureRandom secureRandom;

    public RsaCardAuthenticationService(CardTrustStore trustStore) {
        this(trustStore, new SecureRandom());
    }

    RsaCardAuthenticationService(CardTrustStore trustStore, SecureRandom secureRandom) {
        this.trustStore = trustStore;
        this.secureRandom = secureRandom;
    }

    public RsaCardIdentity readIdentity(CardTransport transport)
            throws CardOperationException, CardAuthenticationException {
        try {
            byte[] keyInfo = requireLength(
                    transport.transmit("GET_RSA_KEY_INFO", ApduCommands.getRsaKeyInfo())
                            .requireSuccess("Đọc thông tin RSA"),
                    RsaCardIdentity.KEY_INFO_BYTES,
                    "RSA key info");
            byte[] cardId = requireLength(
                    transport.transmit("GET_CARD_ID", ApduCommands.getCardId())
                            .requireSuccess("Đọc Card ID"),
                    8,
                    "Card ID");
            byte[] modulus = requireLength(
                    transport.transmit("GET_RSA_PUBLIC_COMPONENT modulus",
                            ApduCommands.getRsaModulus())
                            .requireSuccess("Đọc RSA modulus"),
                    ApduCommands.RSA_MODULUS_BYTES,
                    "RSA modulus");
            byte[] exponent = requireLength(
                    transport.transmit("GET_RSA_PUBLIC_COMPONENT exponent",
                            ApduCommands.getRsaExponent())
                            .requireSuccess("Đọc RSA exponent"),
                    3,
                    "RSA exponent");
            try {
                return RsaCardIdentity.create(keyInfo, cardId, modulus, exponent);
            } finally {
                Arrays.fill(keyInfo, (byte) 0x00);
                Arrays.fill(cardId, (byte) 0x00);
                Arrays.fill(modulus, (byte) 0x00);
                Arrays.fill(exponent, (byte) 0x00);
            }
        } catch (GeneralSecurityException exception) {
            throw new CardAuthenticationException(
                    "CARD_PUBLIC_KEY_INVALID",
                    exception.getMessage(),
                    exception);
        }
    }

    public CardAuthenticationResult authenticate(
            CardTransport transport,
            String readerName) throws CardOperationException,
            CardAuthenticationException, CardTrustException {
        RsaCardIdentity identity = readIdentity(transport);
        TrustedCardKey trusted = trustStore.findByFingerprint(identity.getFingerprint());
        if (trusted == null) {
            reject(identity, null, "KEY_NOT_ENROLLED", readerName,
                    "Public key của thẻ chưa được phát hành trong MySQL.");
        }
        if (!trusted.isActive()) {
            reject(identity, trusted.getId(), "KEY_REVOKED", readerName,
                    "Public key của thẻ đã bị thu hồi.");
        }
        if (!trusted.matches(identity)) {
            reject(identity, trusted.getId(), "KEY_MATERIAL_MISMATCH", readerName,
                    "Card ID hoặc public key không khớp bản ghi phát hành.");
        }

        byte[] challenge = new byte[ApduCommands.RSA_CHALLENGE_BYTES];
        byte[] signature = null;
        try {
            secureRandom.nextBytes(challenge);
            signature = requireLength(
                    transport.transmit("AUTHENTICATE_CHALLENGE",
                            ApduCommands.authenticateChallenge(challenge))
                            .requireSuccess("Xác minh challenge RSA"),
                    ApduCommands.RSA_SIGNATURE_BYTES,
                    "RSA signature");
            if (!verify(identity, challenge, signature)) {
                reject(identity, trusted.getId(), "SIGNATURE_INVALID", readerName,
                        "Chữ ký challenge của thẻ không hợp lệ.");
            }
            trustStore.recordAuthentication(
                    identity, trusted.getId(), "SUCCESS", null, readerName);
            return new CardAuthenticationResult(identity.getFingerprintHex(), identity.getCardId());
        } catch (GeneralSecurityException exception) {
            reject(identity, trusted.getId(), "VERIFIER_ERROR", readerName,
                    "Không thể xác minh chữ ký RSA trên Desktop.");
            throw new AssertionError("unreachable", exception);
        } finally {
            Arrays.fill(challenge, (byte) 0x00);
            if (signature != null) {
                Arrays.fill(signature, (byte) 0x00);
            }
        }
    }

    /** Proves private-key possession during enrollment without trusting the presented key. */
    public void verifyPossession(CardTransport transport, RsaCardIdentity identity)
            throws CardOperationException, CardAuthenticationException {
        if (identity == null) {
            throw new CardAuthenticationException(
                    "CARD_PUBLIC_KEY_INVALID", "Thiếu RSA identity để kiểm chứng phát hành.");
        }
        byte[] challenge = new byte[ApduCommands.RSA_CHALLENGE_BYTES];
        byte[] signature = null;
        try {
            secureRandom.nextBytes(challenge);
            signature = requireLength(
                    transport.transmit("AUTHENTICATE_CHALLENGE",
                            ApduCommands.authenticateChallenge(challenge))
                            .requireSuccess("Xác minh challenge RSA"),
                    ApduCommands.RSA_SIGNATURE_BYTES,
                    "RSA signature");
            if (!verify(identity, challenge, signature)) {
                throw new CardAuthenticationException(
                        "SIGNATURE_INVALID", "Chữ ký challenge của thẻ không hợp lệ.");
            }
        } catch (GeneralSecurityException exception) {
            throw new CardAuthenticationException(
                    "VERIFIER_ERROR", "Không thể xác minh chữ ký RSA trên Desktop.", exception);
        } finally {
            Arrays.fill(challenge, (byte) 0x00);
            if (signature != null) Arrays.fill(signature, (byte) 0x00);
        }
    }

    private void reject(
            RsaCardIdentity identity,
            Long keyId,
            String failureCode,
            String readerName,
            String message) throws CardAuthenticationException, CardTrustException {
        trustStore.recordAuthentication(
                identity, keyId, "REJECTED", failureCode, readerName);
        throw new CardAuthenticationException(failureCode, message);
    }

    static boolean verify(
            RsaCardIdentity identity,
            byte[] challenge,
            byte[] cardSignature) throws GeneralSecurityException {
        byte[] message = signingMessage(challenge);
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(identity.getPublicKey());
            verifier.update(message);
            return verifier.verify(cardSignature);
        } finally {
            Arrays.fill(message, (byte) 0x00);
        }
    }

    static byte[] signingMessage(byte[] challenge) {
        if (challenge == null || challenge.length != ApduCommands.RSA_CHALLENGE_BYTES) {
            throw new IllegalArgumentException("Challenge RSA phải có đúng 32 byte.");
        }
        byte[] message = new byte[SIGNING_DOMAIN.length + 1 + challenge.length];
        System.arraycopy(SIGNING_DOMAIN, 0, message, 0, SIGNING_DOMAIN.length);
        message[SIGNING_DOMAIN.length] = PROTOCOL_VERSION;
        System.arraycopy(challenge, 0, message, SIGNING_DOMAIN.length + 1,
                challenge.length);
        return message;
    }

    private static byte[] requireLength(
            ApduResponse response,
            int expectedLength,
            String field) throws CardAuthenticationException {
        byte[] data = response.getData();
        if (data.length != expectedLength) {
            Arrays.fill(data, (byte) 0x00);
            throw new CardAuthenticationException(
                    "INVALID_RESPONSE_LENGTH",
                    field + " có độ dài phản hồi không hợp lệ.");
        }
        return data;
    }
}

package com.smartcard.equipment.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcard.equipment.card.ApduResponse;
import com.smartcard.equipment.card.CardOperationException;
import com.smartcard.equipment.card.CardTransport;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RsaCardAuthenticationServiceTest {

    private KeyPair keyPair;
    private byte[] modulus;
    private byte[] cardId;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
        modulus = unsignedFixed(
                ((RSAPublicKey) keyPair.getPublic()).getModulus(), 256);
        cardId = new byte[] {1, 3, 5, 7, 9, 11, 13, 15};
    }

    @Test
    void authenticatesEnrolledCardAndAuditsSuccess() throws Exception {
        FakeTrustStore trustStore = new FakeTrustStore("ACTIVE", false);
        RsaCardAuthenticationService service =
                new RsaCardAuthenticationService(trustStore);

        CardAuthenticationResult result = service.authenticate(
                new SigningTransport(false), "test-reader");

        assertNotNull(result.getFingerprintHex());
        assertEquals(64, result.getFingerprintHex().length());
        assertEquals("SUCCESS", trustStore.lastResult);
    }

    @Test
    void rejectsCardThatWasNotEnrolled() {
        FakeTrustStore trustStore = new FakeTrustStore(null, false);
        RsaCardAuthenticationService service =
                new RsaCardAuthenticationService(trustStore);

        CardAuthenticationException exception = assertThrows(
                CardAuthenticationException.class,
                () -> service.authenticate(new SigningTransport(false), "test-reader"));

        assertEquals("KEY_NOT_ENROLLED", exception.getFailureCode());
        assertEquals("REJECTED", trustStore.lastResult);
    }

    @Test
    void rejectsTamperedSignature() {
        FakeTrustStore trustStore = new FakeTrustStore("ACTIVE", false);
        RsaCardAuthenticationService service =
                new RsaCardAuthenticationService(trustStore);

        CardAuthenticationException exception = assertThrows(
                CardAuthenticationException.class,
                () -> service.authenticate(new SigningTransport(true), "test-reader"));

        assertEquals("SIGNATURE_INVALID", exception.getFailureCode());
        assertEquals("REJECTED", trustStore.lastResult);
    }

    @Test
    void rejectsRevokedKeyBeforeChallengeIsTrusted() {
        FakeTrustStore trustStore = new FakeTrustStore("REVOKED", false);
        RsaCardAuthenticationService service =
                new RsaCardAuthenticationService(trustStore);

        CardAuthenticationException exception = assertThrows(
                CardAuthenticationException.class,
                () -> service.authenticate(new SigningTransport(false), "test-reader"));

        assertEquals("KEY_REVOKED", exception.getFailureCode());
        assertEquals("REJECTED", trustStore.lastResult);
    }

    @Test
    void rejectsCardIdOrKeyMaterialMismatch() {
        FakeTrustStore trustStore = new FakeTrustStore("ACTIVE", true);
        RsaCardAuthenticationService service =
                new RsaCardAuthenticationService(trustStore);

        CardAuthenticationException exception = assertThrows(
                CardAuthenticationException.class,
                () -> service.authenticate(new SigningTransport(false), "test-reader"));

        assertEquals("KEY_MATERIAL_MISMATCH", exception.getFailureCode());
        assertEquals("REJECTED", trustStore.lastResult);
    }

    @Test
    void signatureIsBoundToDomainVersionAndChallenge() throws Exception {
        RsaCardIdentity identity = identity();
        byte[] challenge = new byte[32];
        Arrays.fill(challenge, (byte) 0x5A);
        byte[] message = RsaCardAuthenticationService.signingMessage(challenge);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(keyPair.getPrivate());
        signer.update(message);
        byte[] signature = signer.sign();

        assertTrue(RsaCardAuthenticationService.verify(identity, challenge, signature));
        challenge[0] ^= 0x01;
        assertTrue(!RsaCardAuthenticationService.verify(identity, challenge, signature));
    }

    private RsaCardIdentity identity() throws Exception {
        return RsaCardIdentity.create(
                new byte[] {1, 1, 1, 8, 0, 3},
                cardId,
                modulus,
                new byte[] {1, 0, 1});
    }

    private final class SigningTransport implements CardTransport {

        private final boolean tamper;

        private SigningTransport(boolean tamper) {
            this.tamper = tamper;
        }

        @Override
        public ApduResponse transmit(String operation, CommandAPDU command)
                throws CardOperationException {
            try {
                switch (command.getINS()) {
                    case 0x60:
                        return success(new byte[] {1, 1, 1, 8, 0, 3});
                    case 0x10:
                        return success(cardId);
                    case 0x61:
                        return success(command.getP1() == 0 ? modulus : new byte[] {1, 0, 1});
                    case 0x62:
                        byte[] message = RsaCardAuthenticationService.signingMessage(
                                command.getData());
                        Signature signer = Signature.getInstance("SHA256withRSA");
                        signer.initSign(keyPair.getPrivate());
                        signer.update(message);
                        byte[] signature = signer.sign();
                        if (tamper) {
                            signature[0] ^= 0x01;
                        }
                        return success(signature);
                    default:
                        throw new AssertionError("Unexpected INS");
                }
            } catch (Exception exception) {
                throw new AssertionError(exception);
            }
        }
    }

    private final class FakeTrustStore implements CardTrustStore {

        private final String status;
        private final boolean mismatch;
        private String lastResult;

        private FakeTrustStore(String status, boolean mismatch) {
            this.status = status;
            this.mismatch = mismatch;
        }

        @Override
        public TrustedCardKey findByFingerprint(byte[] fingerprint) throws CardTrustException {
            if (status == null) {
                return null;
            }
            try {
                RsaCardIdentity identity = identity();
                byte[] storedCardId = identity.getCardId();
                if (mismatch) {
                    storedCardId[0] ^= 0x01;
                }
                return new TrustedCardKey(
                        7L,
                        storedCardId,
                        identity.getModulus(),
                        identity.getExponent(),
                        identity.getFingerprint(),
                        status);
            } catch (Exception exception) {
                throw new CardTrustException("test setup", exception);
            }
        }

        @Override
        public void enroll(RsaCardIdentity identity) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void recordAuthentication(
                RsaCardIdentity identity,
                Long trustedKeyId,
                String result,
                String failureCode,
                String readerName) {
            lastResult = result;
        }
    }

    private static ApduResponse success(byte[] data) {
        byte[] response = Arrays.copyOf(data, data.length + 2);
        response[response.length - 2] = (byte) 0x90;
        response[response.length - 1] = 0x00;
        return ApduResponse.from(new ResponseAPDU(response));
    }

    private static byte[] unsignedFixed(BigInteger value, int length) {
        byte[] encoded = value.toByteArray();
        if (encoded.length == length) {
            return encoded;
        }
        if (encoded.length == length + 1 && encoded[0] == 0) {
            return Arrays.copyOfRange(encoded, 1, encoded.length);
        }
        byte[] result = new byte[length];
        System.arraycopy(encoded, 0, result, length - encoded.length, encoded.length);
        return result;
    }
}

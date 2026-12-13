package equipmentcard;

import javacard.framework.JCSystem;
import javacard.framework.Util;
import javacard.security.KeyBuilder;
import javacard.security.KeyPair;
import javacard.security.RSAPublicKey;
import javacard.security.RandomData;
import javacard.security.Signature;

/** Persistent RSA card identity and challenge signing for protocol version 1. */
final class RsaAuthenticationManager {

    static final byte PROTOCOL_VERSION = (byte) 0x01;
    static final byte KEY_ALGORITHM_RSA = (byte) 0x01;
    static final byte SIGNATURE_ALGORITHM_SHA256_RSA_PKCS1 = (byte) 0x01;
    static final byte COMPONENT_MODULUS = (byte) 0x00;
    static final byte COMPONENT_EXPONENT = (byte) 0x01;
    static final short KEY_SIZE_BITS = KeyBuilder.LENGTH_RSA_2048;
    static final short MODULUS_LENGTH = (short) 256;
    static final short EXPONENT_LENGTH = (short) 3;
    private static final short SIGNING_DOMAIN_LENGTH = (short) 8;
    private static final short SIGNING_MESSAGE_LENGTH = (short) 41;

    private static final byte[] PUBLIC_EXPONENT = new byte[] {
        (byte) 0x01, (byte) 0x00, (byte) 0x01
    };
    private static final byte[] SIGNING_DOMAIN = new byte[] {
        (byte) 'S', (byte) 'C', (byte) '-', (byte) 'A',
        (byte) 'U', (byte) 'T', (byte) 'H', (byte) '1'
    };
    private final byte[] cardId;
    private final KeyPair keyPair;
    private final RSAPublicKey publicKey;
    private final Signature signer;
    private final byte[] signingMessage;

    RsaAuthenticationManager() {
        cardId = new byte[ApduConstants.CARD_ID_LENGTH];
        RandomData random = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
        random.generateData(cardId, (short) 0, (short) cardId.length);

        keyPair = new KeyPair(KeyPair.ALG_RSA_CRT, KEY_SIZE_BITS);
        publicKey = (RSAPublicKey) keyPair.getPublic();
        publicKey.setExponent(
            PUBLIC_EXPONENT,
            (short) 0,
            EXPONENT_LENGTH
        );
        keyPair.genKeyPair();

        signer = Signature.getInstance(
            Signature.ALG_RSA_SHA_256_PKCS1,
            false
        );
        signingMessage = JCSystem.makeTransientByteArray(
            SIGNING_MESSAGE_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
    }

    boolean isInitialized() {
        return publicKey.isInitialized() && keyPair.getPrivate().isInitialized();
    }

    void copyCardId(byte[] output, short outputOffset) {
        Util.arrayCopyNonAtomic(
            cardId,
            (short) 0,
            output,
            outputOffset,
            (short) cardId.length
        );
    }

    short getPublicComponent(byte component, byte[] output, short outputOffset) {
        if (component == COMPONENT_MODULUS) {
            return publicKey.getModulus(output, outputOffset);
        }
        if (component == COMPONENT_EXPONENT) {
            return publicKey.getExponent(output, outputOffset);
        }
        return (short) -1;
    }

    short signChallenge(
            byte[] challenge,
            short challengeOffset,
            byte[] output,
            short outputOffset) {
        Util.arrayCopyNonAtomic(
            SIGNING_DOMAIN,
            (short) 0,
            signingMessage,
            (short) 0,
            SIGNING_DOMAIN_LENGTH
        );
        signingMessage[SIGNING_DOMAIN_LENGTH] = PROTOCOL_VERSION;
        Util.arrayCopyNonAtomic(
            challenge,
            challengeOffset,
            signingMessage,
            (short) (SIGNING_DOMAIN_LENGTH + 1),
            ApduConstants.RSA_CHALLENGE_LENGTH
        );
        try {
            signer.init(keyPair.getPrivate(), Signature.MODE_SIGN);
            return signer.sign(
                signingMessage,
                (short) 0,
                SIGNING_MESSAGE_LENGTH,
                output,
                outputOffset
            );
        } finally {
            Util.arrayFillNonAtomic(
                signingMessage,
                (short) 0,
                SIGNING_MESSAGE_LENGTH,
                (byte) 0x00
            );
        }
    }

    void clearTransientState() {
        Util.arrayFillNonAtomic(
            signingMessage,
            (short) 0,
            SIGNING_MESSAGE_LENGTH,
            (byte) 0x00
        );
    }
}

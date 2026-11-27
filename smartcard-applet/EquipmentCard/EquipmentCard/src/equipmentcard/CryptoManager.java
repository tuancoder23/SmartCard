package equipmentcard;

import javacard.framework.APDU;
import javacard.framework.ISO7816;
import javacard.framework.ISOException;
import javacard.framework.JCSystem;
import javacard.framework.Util;
import javacard.security.AESKey;
import javacard.security.CryptoException;
import javacard.security.KeyBuilder;
import javacard.security.RandomData;
import javacard.security.Signature;
import javacardx.crypto.Cipher;

/** AES-CBC, fixed-length CBC-MAC and transient profile workspace. */
final class CryptoManager {

    static final short AES_BLOCK_LENGTH = (short) 16;
    static final short MAX_CIPHERTEXT_LENGTH = (short) 128;
    static final short MAC_LENGTH = (short) 16;

    private static final short MAC_HEADER_LENGTH = (short) 16;
    private static final short MAC_IV_OFFSET = MAC_HEADER_LENGTH;
    private static final short MAC_CIPHERTEXT_OFFSET =
        (short) (MAC_IV_OFFSET + AES_BLOCK_LENGTH);
    private static final short MAC_INPUT_LENGTH =
        (short) (MAC_CIPHERTEXT_OFFSET + MAX_CIPHERTEXT_LENGTH);

    private final AESKey encryptionKey;
    private final AESKey macKey;
    private final RandomData secureRandom;
    private final Cipher aesCbcCipher;
    private final Signature aesCbcMac;

    private final byte[] transientPlaintext;
    private final byte[] transientCiphertext;
    private final byte[] transientMacInput;
    private final byte[] transientIv;
    private final byte[] transientMac;

    CryptoManager() {
        encryptionKey = (AESKey) KeyBuilder.buildKey(
            KeyBuilder.TYPE_AES,
            KeyBuilder.LENGTH_AES_128,
            false
        );
        macKey = (AESKey) KeyBuilder.buildKey(
            KeyBuilder.TYPE_AES,
            KeyBuilder.LENGTH_AES_128,
            false
        );
        secureRandom = RandomData.getInstance(RandomData.ALG_SECURE_RANDOM);
        aesCbcCipher = Cipher.getInstance(
            Cipher.ALG_AES_BLOCK_128_CBC_NOPAD,
            false
        );
        aesCbcMac = Signature.getInstance(
            Signature.ALG_AES_MAC_128_NOPAD,
            false
        );

        transientPlaintext = JCSystem.makeTransientByteArray(
            MAX_CIPHERTEXT_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientCiphertext = JCSystem.makeTransientByteArray(
            MAX_CIPHERTEXT_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientMacInput = JCSystem.makeTransientByteArray(
            MAC_INPUT_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientIv = JCSystem.makeTransientByteArray(
            AES_BLOCK_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientMac = JCSystem.makeTransientByteArray(
            MAC_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );

        generateProfileKeys();
    }

    void encryptAndStore(
            byte[] source,
            short sourceOffset,
            short profileLength,
            ProfileStorage storage) {
        clearTransientBuffers();
        Util.arrayCopyNonAtomic(
            source,
            sourceOffset,
            transientPlaintext,
            (short) 0,
            profileLength
        );
        Util.arrayFillNonAtomic(
            source,
            sourceOffset,
            profileLength,
            (byte) 0x00
        );

        short paddingLength = (short) (
            AES_BLOCK_LENGTH - (short) (profileLength % AES_BLOCK_LENGTH)
        );
        Util.arrayFillNonAtomic(
            transientPlaintext,
            profileLength,
            paddingLength,
            (byte) paddingLength
        );
        short ciphertextLength = (short) (profileLength + paddingLength);

        try {
            secureRandom.generateData(
                transientIv,
                (short) 0,
                AES_BLOCK_LENGTH
            );
            aesCbcCipher.init(
                encryptionKey,
                Cipher.MODE_ENCRYPT,
                transientIv,
                (short) 0,
                AES_BLOCK_LENGTH
            );
            short producedLength = aesCbcCipher.doFinal(
                transientPlaintext,
                (short) 0,
                ciphertextLength,
                transientCiphertext,
                (short) 0
            );
            if (producedLength != ciphertextLength ||
                !calculateProfileMac(
                    profileLength,
                    ciphertextLength,
                    transientIv,
                    transientCiphertext,
                    transientMac
                )) {
                clearTransientBuffers();
                ISOException.throwIt(ISO7816.SW_UNKNOWN);
            }
        } catch (CryptoException exception) {
            clearTransientBuffers();
            ISOException.throwIt(ISO7816.SW_UNKNOWN);
        }

        storage.replace(
            transientIv,
            transientCiphertext,
            transientMac,
            profileLength,
            ciphertextLength
        );
        clearTransientBuffers();
    }

    short decryptAndValidate(ProfileStorage storage) {
        if (!verifyStoredProfileMac(storage)) {
            failIntegrity(storage);
        }

        short plaintextLength = (short) -1;
        try {
            aesCbcCipher.init(
                encryptionKey,
                Cipher.MODE_DECRYPT,
                storage.getIv(),
                (short) 0,
                AES_BLOCK_LENGTH
            );
            short producedLength = aesCbcCipher.doFinal(
                storage.getCiphertext(),
                (short) 0,
                storage.getCiphertextLength(),
                transientPlaintext,
                (short) 0
            );
            plaintextLength = removeAndValidatePadding(producedLength);
        } catch (CryptoException exception) {
            failIntegrity(storage);
        }

        if (plaintextLength != storage.getPlaintextLength() ||
            !ProfileCodec.isValid(
                transientPlaintext,
                (short) 0,
                plaintextLength
            )) {
            failIntegrity(storage);
        }
        return plaintextLength;
    }

    void sendPlaintext(APDU apdu, short length) {
        apdu.setOutgoingLength(length);
        apdu.sendBytesLong(transientPlaintext, (short) 0, length);
        clearTransientBuffers();
    }

    void clearTransientBuffers() {
        Util.arrayFillNonAtomic(
            transientPlaintext,
            (short) 0,
            MAX_CIPHERTEXT_LENGTH,
            (byte) 0x00
        );
        Util.arrayFillNonAtomic(
            transientCiphertext,
            (short) 0,
            MAX_CIPHERTEXT_LENGTH,
            (byte) 0x00
        );
        Util.arrayFillNonAtomic(
            transientMacInput,
            (short) 0,
            MAC_INPUT_LENGTH,
            (byte) 0x00
        );
        Util.arrayFillNonAtomic(
            transientIv,
            (short) 0,
            AES_BLOCK_LENGTH,
            (byte) 0x00
        );
        Util.arrayFillNonAtomic(
            transientMac,
            (short) 0,
            MAC_LENGTH,
            (byte) 0x00
        );
    }

    private void generateProfileKeys() {
        secureRandom.generateData(
            transientPlaintext,
            (short) 0,
            (short) (AES_BLOCK_LENGTH * 2)
        );
        encryptionKey.setKey(transientPlaintext, (short) 0);
        macKey.setKey(transientPlaintext, AES_BLOCK_LENGTH);
        clearTransientBuffers();
    }

    private boolean calculateProfileMac(
            short plaintextLength,
            short ciphertextLength,
            byte[] iv,
            byte[] ciphertext,
            byte[] outputMac) {
        prepareMacInput(
            plaintextLength,
            ciphertextLength,
            iv,
            ciphertext
        );
        aesCbcMac.init(macKey, Signature.MODE_SIGN);
        short producedLength = aesCbcMac.sign(
            transientMacInput,
            (short) 0,
            MAC_INPUT_LENGTH,
            outputMac,
            (short) 0
        );
        return producedLength == MAC_LENGTH;
    }

    private boolean verifyStoredProfileMac(ProfileStorage storage) {
        try {
            prepareMacInput(
                storage.getPlaintextLength(),
                storage.getCiphertextLength(),
                storage.getIv(),
                storage.getCiphertext()
            );
            aesCbcMac.init(macKey, Signature.MODE_VERIFY);
            return aesCbcMac.verify(
                transientMacInput,
                (short) 0,
                MAC_INPUT_LENGTH,
                storage.getMac(),
                (short) 0,
                MAC_LENGTH
            );
        } catch (CryptoException exception) {
            return false;
        }
    }

    private void prepareMacInput(
            short plaintextLength,
            short ciphertextLength,
            byte[] iv,
            byte[] ciphertext) {
        Util.arrayFillNonAtomic(
            transientMacInput,
            (short) 0,
            MAC_INPUT_LENGTH,
            (byte) 0x00
        );
        transientMacInput[0] = (byte) 0x50;
        transientMacInput[1] = (byte) 0x52;
        transientMacInput[2] = (byte) 0x4F;
        transientMacInput[3] = (byte) 0x46;
        transientMacInput[4] = (byte) 0x49;
        transientMacInput[5] = (byte) 0x4C;
        transientMacInput[6] = (byte) 0x45;
        transientMacInput[7] = (byte) 0x31;
        transientMacInput[8] = ProfileCodec.FORMAT_VERSION;
        Util.setShort(transientMacInput, (short) 9, plaintextLength);
        Util.setShort(transientMacInput, (short) 11, ciphertextLength);
        Util.arrayCopyNonAtomic(
            iv,
            (short) 0,
            transientMacInput,
            MAC_IV_OFFSET,
            AES_BLOCK_LENGTH
        );
        Util.arrayCopyNonAtomic(
            ciphertext,
            (short) 0,
            transientMacInput,
            MAC_CIPHERTEXT_OFFSET,
            MAX_CIPHERTEXT_LENGTH
        );
    }

    private short removeAndValidatePadding(short producedLength) {
        if (producedLength <= (short) 0 ||
            producedLength > MAX_CIPHERTEXT_LENGTH ||
            (short) (producedLength % AES_BLOCK_LENGTH) != (short) 0) {
            return (short) -1;
        }

        short paddingLength = (short) (
            transientPlaintext[(short) (producedLength - 1)] & 0x00FF
        );
        if (paddingLength <= (short) 0 ||
            paddingLength > AES_BLOCK_LENGTH ||
            paddingLength > producedLength) {
            return (short) -1;
        }

        short paddingOffset = (short) (producedLength - paddingLength);
        short cursor = paddingOffset;
        byte expectedPadding = (byte) paddingLength;
        byte difference = (byte) 0x00;
        while (cursor < producedLength) {
            difference |= (byte) (
                transientPlaintext[cursor] ^ expectedPadding
            );
            cursor++;
        }
        if (difference != (byte) 0x00) {
            return (short) -1;
        }
        return paddingOffset;
    }

    private void failIntegrity(ProfileStorage storage) {
        storage.markInvalid();
        clearTransientBuffers();
        ISOException.throwIt(ApduConstants.SW_INTEGRITY_CHECK_FAILED);
    }
}

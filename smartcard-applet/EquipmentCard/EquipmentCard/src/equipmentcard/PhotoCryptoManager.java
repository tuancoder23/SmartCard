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

/** Streaming AES-CBC and fixed-capacity MAC support for Photo v1. */
final class PhotoCryptoManager {

    static final short AES_BLOCK_LENGTH = (short) 16;
    static final short MAC_LENGTH = (short) 16;
    static final short MAX_PHOTO_LENGTH = (short) 12288;
    static final short MAX_CIPHERTEXT_LENGTH = (short) 12304;
    static final short MAX_CHUNK_LENGTH = (short) 224;
    static final byte PHOTO_VERSION = (byte) 0x01;
    static final byte PHOTO_FORMAT_JPEG = (byte) 0x01;
    static final short PHOTO_WIDTH = (short) 128;
    static final short PHOTO_HEIGHT = (short) 192;

    private static final short TRANSIENT_BLOCK_LENGTH = (short) 240;
    private static final short MAC_TAIL_OFFSET =
        (short) (MAX_CIPHERTEXT_LENGTH - MAC_LENGTH);

    private final AESKey encryptionKey;
    private final AESKey macKey;
    private final RandomData secureRandom;
    private final Cipher aesCbcCipher;
    private final Signature aesCbcMac;
    private final byte[] transientPlaintext;
    private final byte[] transientCiphertext;
    private final byte[] transientIv;
    private final byte[] transientHeader;
    private final byte[] transientMac;
    private final byte[] transientZeros;
    private final byte[] integrityVerified;

    PhotoCryptoManager() {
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
            TRANSIENT_BLOCK_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientCiphertext = JCSystem.makeTransientByteArray(
            TRANSIENT_BLOCK_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientIv = JCSystem.makeTransientByteArray(
            AES_BLOCK_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientHeader = JCSystem.makeTransientByteArray(
            AES_BLOCK_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientMac = JCSystem.makeTransientByteArray(
            MAC_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        transientZeros = JCSystem.makeTransientByteArray(
            MAX_CHUNK_LENGTH,
            JCSystem.CLEAR_ON_DESELECT
        );
        integrityVerified = JCSystem.makeTransientByteArray(
            (short) 1,
            JCSystem.CLEAR_ON_DESELECT
        );

        generatePhotoKeys();
    }

    void begin(
            PhotoStorage storage,
            byte format,
            short width,
            short height,
            short plaintextLength) {
        clearTransientBuffers();
        secureRandom.generateData(transientIv, (short) 0, AES_BLOCK_LENGTH);
        storage.begin(format, width, height, plaintextLength, transientIv);
        clearTransientBuffers();
    }

    void appendChunk(
            PhotoStorage storage,
            byte[] source,
            short sourceOffset,
            short sourceLength) {
        boolean finalChunk = (short) (
            storage.getReceivedPlaintextLength() + sourceLength
        ) == storage.getPlaintextLength();

        Util.arrayCopyNonAtomic(
            source,
            sourceOffset,
            transientPlaintext,
            (short) 0,
            sourceLength
        );
        Util.arrayFillNonAtomic(
            source,
            sourceOffset,
            sourceLength,
            (byte) 0x00
        );

        short inputLength = sourceLength;
        if (finalChunk) {
            short paddingLength = (short) (
                AES_BLOCK_LENGTH - (short) (sourceLength % AES_BLOCK_LENGTH)
            );
            Util.arrayFillNonAtomic(
                transientPlaintext,
                sourceLength,
                paddingLength,
                (byte) paddingLength
            );
            inputLength = (short) (sourceLength + paddingLength);
        }

        if (storage.getCiphertextLength() == (short) 0) {
            Util.arrayCopyNonAtomic(
                storage.getIv(),
                (short) 0,
                transientIv,
                (short) 0,
                AES_BLOCK_LENGTH
            );
        } else {
            Util.arrayCopyNonAtomic(
                storage.getCiphertext(),
                (short) (storage.getCiphertextLength() - AES_BLOCK_LENGTH),
                transientIv,
                (short) 0,
                AES_BLOCK_LENGTH
            );
        }

        try {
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
                inputLength,
                transientCiphertext,
                (short) 0
            );
            if (producedLength != inputLength) {
                storage.invalidate();
                clearTransientBuffers();
                ISOException.throwIt(ISO7816.SW_UNKNOWN);
            }
            storage.appendCiphertext(
                transientCiphertext,
                producedLength,
                sourceLength
            );
        } catch (CryptoException exception) {
            storage.invalidate();
            clearTransientBuffers();
            ISOException.throwIt(ISO7816.SW_UNKNOWN);
        }
        clearTransientBuffers();
    }

    void commit(PhotoStorage storage) {
        try {
            if (!calculateMac(storage, transientMac)) {
                storage.invalidate();
                clearTransientBuffers();
                ISOException.throwIt(ISO7816.SW_UNKNOWN);
            }
            storage.complete(transientMac);
            integrityVerified[0] = (byte) 0x01;
        } catch (CryptoException exception) {
            storage.invalidate();
            clearTransientBuffers();
            ISOException.throwIt(ISO7816.SW_UNKNOWN);
        }
        clearWorkBuffers();
    }

    void ensureIntegrity(PhotoStorage storage) {
        if (integrityVerified[0] == (byte) 0x01) {
            return;
        }
        if (!hasValidStructure(storage) || !verifyMac(storage)) {
            failIntegrity(storage);
        }
        integrityVerified[0] = (byte) 0x01;
    }

    short decryptChunk(
            PhotoStorage storage,
            short plaintextOffset,
            short requestedLength) {
        ensureIntegrity(storage);
        boolean finalChunk = (short) (
            plaintextOffset + requestedLength
        ) == storage.getPlaintextLength();
        short ciphertextLength = requestedLength;
        if (finalChunk) {
            ciphertextLength = (short) (
                storage.getCiphertextLength() - plaintextOffset
            );
        }

        if (plaintextOffset == (short) 0) {
            Util.arrayCopyNonAtomic(
                storage.getIv(),
                (short) 0,
                transientIv,
                (short) 0,
                AES_BLOCK_LENGTH
            );
        } else {
            Util.arrayCopyNonAtomic(
                storage.getCiphertext(),
                (short) (plaintextOffset - AES_BLOCK_LENGTH),
                transientIv,
                (short) 0,
                AES_BLOCK_LENGTH
            );
        }

        try {
            aesCbcCipher.init(
                encryptionKey,
                Cipher.MODE_DECRYPT,
                transientIv,
                (short) 0,
                AES_BLOCK_LENGTH
            );
            short producedLength = aesCbcCipher.doFinal(
                storage.getCiphertext(),
                plaintextOffset,
                ciphertextLength,
                transientPlaintext,
                (short) 0
            );
            if (finalChunk) {
                if (!hasValidPadding(producedLength, requestedLength)) {
                    failIntegrity(storage);
                }
            } else if (producedLength != requestedLength) {
                failIntegrity(storage);
            }
        } catch (CryptoException exception) {
            failIntegrity(storage);
        }
        return requestedLength;
    }

    void sendPlaintext(APDU apdu, short length) {
        apdu.setOutgoingLength(length);
        apdu.sendBytesLong(transientPlaintext, (short) 0, length);
        clearWorkBuffers();
    }

    void resetSession() {
        clearTransientBuffers();
    }

    void invalidateSession() {
        integrityVerified[0] = (byte) 0x00;
        clearWorkBuffers();
    }

    private void generatePhotoKeys() {
        secureRandom.generateData(
            transientPlaintext,
            (short) 0,
            (short) (AES_BLOCK_LENGTH * 2)
        );
        encryptionKey.setKey(transientPlaintext, (short) 0);
        macKey.setKey(transientPlaintext, AES_BLOCK_LENGTH);
        clearTransientBuffers();
    }

    private boolean calculateMac(PhotoStorage storage, byte[] outputMac) {
        prepareHeader(storage);
        aesCbcMac.init(macKey, Signature.MODE_SIGN);
        updateMacPrefix(storage);
        short actualBeforeTail = storage.getCiphertextLength();
        if (actualBeforeTail > MAC_TAIL_OFFSET) {
            actualBeforeTail = MAC_TAIL_OFFSET;
        }
        updateArray(storage.getCiphertext(), (short) 0, actualBeforeTail);
        updateZeros((short) (MAC_TAIL_OFFSET - actualBeforeTail));
        short producedLength;
        if (storage.getCiphertextLength() == MAX_CIPHERTEXT_LENGTH) {
            producedLength = aesCbcMac.sign(
                storage.getCiphertext(),
                MAC_TAIL_OFFSET,
                MAC_LENGTH,
                outputMac,
                (short) 0
            );
        } else {
            producedLength = aesCbcMac.sign(
                transientZeros,
                (short) 0,
                MAC_LENGTH,
                outputMac,
                (short) 0
            );
        }
        return producedLength == MAC_LENGTH;
    }

    private boolean verifyMac(PhotoStorage storage) {
        try {
            prepareHeader(storage);
            aesCbcMac.init(macKey, Signature.MODE_VERIFY);
            updateMacPrefix(storage);
            short actualBeforeTail = storage.getCiphertextLength();
            if (actualBeforeTail > MAC_TAIL_OFFSET) {
                actualBeforeTail = MAC_TAIL_OFFSET;
            }
            updateArray(storage.getCiphertext(), (short) 0, actualBeforeTail);
            updateZeros((short) (MAC_TAIL_OFFSET - actualBeforeTail));
            if (storage.getCiphertextLength() == MAX_CIPHERTEXT_LENGTH) {
                return aesCbcMac.verify(
                    storage.getCiphertext(),
                    MAC_TAIL_OFFSET,
                    MAC_LENGTH,
                    storage.getMac(),
                    (short) 0,
                    MAC_LENGTH
                );
            }
            return aesCbcMac.verify(
                transientZeros,
                (short) 0,
                MAC_LENGTH,
                storage.getMac(),
                (short) 0,
                MAC_LENGTH
            );
        } catch (CryptoException exception) {
            return false;
        }
    }

    private void updateMacPrefix(PhotoStorage storage) {
        aesCbcMac.update(
            transientHeader,
            (short) 0,
            AES_BLOCK_LENGTH
        );
        aesCbcMac.update(
            storage.getIv(),
            (short) 0,
            AES_BLOCK_LENGTH
        );
    }

    private void updateArray(byte[] value, short offset, short length) {
        short remaining = length;
        short cursor = offset;
        while (remaining > (short) 0) {
            short currentLength = remaining;
            if (currentLength > MAX_CHUNK_LENGTH) {
                currentLength = MAX_CHUNK_LENGTH;
            }
            aesCbcMac.update(value, cursor, currentLength);
            cursor = (short) (cursor + currentLength);
            remaining = (short) (remaining - currentLength);
        }
    }

    private void updateZeros(short length) {
        short remaining = length;
        while (remaining > (short) 0) {
            short currentLength = remaining;
            if (currentLength > MAX_CHUNK_LENGTH) {
                currentLength = MAX_CHUNK_LENGTH;
            }
            aesCbcMac.update(
                transientZeros,
                (short) 0,
                currentLength
            );
            remaining = (short) (remaining - currentLength);
        }
    }

    private void prepareHeader(PhotoStorage storage) {
        Util.arrayFillNonAtomic(
            transientHeader,
            (short) 0,
            AES_BLOCK_LENGTH,
            (byte) 0x00
        );
        transientHeader[0] = (byte) 0x50;
        transientHeader[1] = (byte) 0x48;
        transientHeader[2] = (byte) 0x4F;
        transientHeader[3] = (byte) 0x54;
        transientHeader[4] = (byte) 0x4F;
        transientHeader[5] = (byte) 0x30;
        transientHeader[6] = (byte) 0x30;
        transientHeader[7] = (byte) 0x31;
        transientHeader[8] = PHOTO_VERSION;
        transientHeader[9] = storage.getFormat();
        Util.setShort(transientHeader, (short) 10, storage.getWidth());
        Util.setShort(transientHeader, (short) 12, storage.getHeight());
        Util.setShort(
            transientHeader,
            (short) 14,
            storage.getPlaintextLength()
        );
    }

    private boolean hasValidStructure(PhotoStorage storage) {
        short plaintextLength = storage.getPlaintextLength();
        if (!storage.isValid() ||
            storage.getFormat() != PHOTO_FORMAT_JPEG ||
            storage.getWidth() != PHOTO_WIDTH ||
            storage.getHeight() != PHOTO_HEIGHT ||
            plaintextLength < (short) 4 ||
            plaintextLength > MAX_PHOTO_LENGTH) {
            return false;
        }
        short expectedPadding = (short) (
            AES_BLOCK_LENGTH - (short) (plaintextLength % AES_BLOCK_LENGTH)
        );
        return storage.getCiphertextLength() ==
            (short) (plaintextLength + expectedPadding);
    }

    private boolean hasValidPadding(
            short producedLength,
            short expectedPlaintextLength) {
        if (producedLength <= expectedPlaintextLength ||
            producedLength > TRANSIENT_BLOCK_LENGTH) {
            return false;
        }
        short paddingLength = (short) (
            producedLength - expectedPlaintextLength
        );
        if (paddingLength < (short) 1 ||
            paddingLength > AES_BLOCK_LENGTH) {
            return false;
        }
        byte difference = (byte) 0x00;
        short cursor = expectedPlaintextLength;
        while (cursor < producedLength) {
            difference |= (byte) (
                transientPlaintext[cursor] ^ (byte) paddingLength
            );
            cursor++;
        }
        return difference == (byte) 0x00;
    }

    private void failIntegrity(PhotoStorage storage) {
        storage.invalidate();
        clearTransientBuffers();
        ISOException.throwIt(ApduConstants.SW_INTEGRITY_CHECK_FAILED);
    }

    private void clearWorkBuffers() {
        Util.arrayFillNonAtomic(
            transientPlaintext,
            (short) 0,
            TRANSIENT_BLOCK_LENGTH,
            (byte) 0x00
        );
        Util.arrayFillNonAtomic(
            transientCiphertext,
            (short) 0,
            TRANSIENT_BLOCK_LENGTH,
            (byte) 0x00
        );
        Util.arrayFillNonAtomic(
            transientIv,
            (short) 0,
            AES_BLOCK_LENGTH,
            (byte) 0x00
        );
        Util.arrayFillNonAtomic(
            transientHeader,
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

    private void clearTransientBuffers() {
        clearWorkBuffers();
        Util.arrayFillNonAtomic(
            transientZeros,
            (short) 0,
            MAX_CHUNK_LENGTH,
            (byte) 0x00
        );
        integrityVerified[0] = (byte) 0x00;
    }
}

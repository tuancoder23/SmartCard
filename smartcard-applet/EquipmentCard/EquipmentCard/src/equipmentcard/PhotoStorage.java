package equipmentcard;

import javacard.framework.JCSystem;
import javacard.framework.Util;

/** Persistent encrypted Photo v1 record and sequential-write state. */
final class PhotoStorage {

    private final byte[] photoIv;
    private final byte[] photoCiphertext;
    private final byte[] photoMac;
    private byte photoFormat;
    private short photoWidth;
    private short photoHeight;
    private short photoPlaintextLength;
    private short photoCiphertextLength;
    private short receivedPlaintextLength;
    private boolean photoValid;
    private boolean writeInProgress;

    PhotoStorage() {
        photoIv = new byte[PhotoCryptoManager.AES_BLOCK_LENGTH];
        photoCiphertext = new byte[PhotoCryptoManager.MAX_CIPHERTEXT_LENGTH];
        photoMac = new byte[PhotoCryptoManager.MAC_LENGTH];
        photoValid = false;
        writeInProgress = false;
    }

    void begin(
            byte format,
            short width,
            short height,
            short plaintextLength,
            byte[] iv) {
        invalidate();
        Util.arrayCopyNonAtomic(
            iv,
            (short) 0,
            photoIv,
            (short) 0,
            PhotoCryptoManager.AES_BLOCK_LENGTH
        );
        JCSystem.beginTransaction();
        writeInProgress = true;
        photoFormat = format;
        photoWidth = width;
        photoHeight = height;
        photoPlaintextLength = plaintextLength;
        JCSystem.commitTransaction();
    }

    void appendCiphertext(
            byte[] ciphertext,
            short ciphertextLength,
            short plaintextLength) {
        short destinationOffset = photoCiphertextLength;
        Util.arrayCopyNonAtomic(
            ciphertext,
            (short) 0,
            photoCiphertext,
            destinationOffset,
            ciphertextLength
        );
        JCSystem.beginTransaction();
        photoCiphertextLength = (short) (
            photoCiphertextLength + ciphertextLength
        );
        receivedPlaintextLength = (short) (
            receivedPlaintextLength + plaintextLength
        );
        JCSystem.commitTransaction();
    }

    void complete(byte[] mac) {
        Util.arrayCopyNonAtomic(
            mac,
            (short) 0,
            photoMac,
            (short) 0,
            PhotoCryptoManager.MAC_LENGTH
        );
        JCSystem.beginTransaction();
        writeInProgress = false;
        photoValid = true;
        JCSystem.commitTransaction();
    }

    void invalidate() {
        JCSystem.beginTransaction();
        photoValid = false;
        writeInProgress = false;
        photoFormat = (byte) 0x00;
        photoWidth = (short) 0;
        photoHeight = (short) 0;
        photoPlaintextLength = (short) 0;
        photoCiphertextLength = (short) 0;
        receivedPlaintextLength = (short) 0;
        JCSystem.commitTransaction();
    }

    boolean isValid() {
        return photoValid;
    }

    boolean isWriteInProgress() {
        return writeInProgress;
    }

    byte getFormat() {
        return photoFormat;
    }

    short getWidth() {
        return photoWidth;
    }

    short getHeight() {
        return photoHeight;
    }

    short getPlaintextLength() {
        return photoPlaintextLength;
    }

    short getCiphertextLength() {
        return photoCiphertextLength;
    }

    short getReceivedPlaintextLength() {
        return receivedPlaintextLength;
    }

    byte[] getIv() {
        return photoIv;
    }

    byte[] getCiphertext() {
        return photoCiphertext;
    }

    byte[] getMac() {
        return photoMac;
    }
}

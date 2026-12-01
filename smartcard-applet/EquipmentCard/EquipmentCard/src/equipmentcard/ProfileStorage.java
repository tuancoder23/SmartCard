package equipmentcard;

import javacard.framework.JCSystem;
import javacard.framework.Util;

/** Persistent encrypted profile record and its completion metadata. */
final class ProfileStorage {

    private final byte[] profileIv;
    private final byte[] profileCiphertext;
    private final byte[] profileMac;
    private short profilePlaintextLength;
    private short profileCiphertextLength;
    private boolean profileValid;

    ProfileStorage() {
        profileIv = new byte[CryptoManager.AES_BLOCK_LENGTH];
        profileCiphertext = new byte[CryptoManager.MAX_CIPHERTEXT_LENGTH];
        profileMac = new byte[CryptoManager.MAC_LENGTH];
        profilePlaintextLength = (short) 0;
        profileCiphertextLength = (short) 0;
        profileValid = false;
    }

    boolean isValid() {
        return profileValid;
    }

    short getPlaintextLength() {
        return profilePlaintextLength;
    }

    short getCiphertextLength() {
        return profileCiphertextLength;
    }

    byte[] getIv() {
        return profileIv;
    }

    byte[] getCiphertext() {
        return profileCiphertext;
    }

    byte[] getMac() {
        return profileMac;
    }

    void replace(
            byte[] iv,
            byte[] ciphertext,
            byte[] mac,
            short plaintextLength,
            short ciphertextLength) {
        markInvalid();
        Util.arrayCopyNonAtomic(
            iv,
            (short) 0,
            profileIv,
            (short) 0,
            CryptoManager.AES_BLOCK_LENGTH
        );
        Util.arrayCopyNonAtomic(
            ciphertext,
            (short) 0,
            profileCiphertext,
            (short) 0,
            CryptoManager.MAX_CIPHERTEXT_LENGTH
        );
        Util.arrayCopyNonAtomic(
            mac,
            (short) 0,
            profileMac,
            (short) 0,
            CryptoManager.MAC_LENGTH
        );
        markValid(plaintextLength, ciphertextLength);
    }

    void markInvalid() {
        JCSystem.beginTransaction();
        profileValid = false;
        profilePlaintextLength = (short) 0;
        profileCiphertextLength = (short) 0;
        JCSystem.commitTransaction();
    }

    private void markValid(short plaintextLength, short ciphertextLength) {
        JCSystem.beginTransaction();
        profilePlaintextLength = plaintextLength;
        profileCiphertextLength = ciphertextLength;
        profileValid = true;
        JCSystem.commitTransaction();
    }
}

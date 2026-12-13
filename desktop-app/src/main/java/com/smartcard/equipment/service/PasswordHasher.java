package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** PBKDF2 password hashing; plaintext passwords are never stored or logged. */
final class PasswordHasher {

    private static final int ITERATIONS = 210_000;
    private static final int SALT_BYTES = 16;
    private static final int KEY_BITS = 256;
    private final SecureRandom random = new SecureRandom();

    String hash(char[] password) throws DatabaseAccessException {
        if (password == null || password.length < 8 || password.length > 128) {
            throw new DatabaseAccessException("Mật khẩu phải có từ 8 đến 128 ký tự.");
        }
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_BITS);
        byte[] derived = null;
        try {
            derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return "pbkdf2-sha256$" + ITERATIONS + "$"
                    + Base64.getEncoder().encodeToString(salt) + "$"
                    + Base64.getEncoder().encodeToString(derived);
        } catch (GeneralSecurityException exception) {
            throw new DatabaseAccessException("Không thể băm mật khẩu an toàn.", exception);
        } finally {
            spec.clearPassword();
            java.util.Arrays.fill(salt, (byte) 0x00);
            if (derived != null) {
                java.util.Arrays.fill(derived, (byte) 0x00);
            }
        }
    }
}

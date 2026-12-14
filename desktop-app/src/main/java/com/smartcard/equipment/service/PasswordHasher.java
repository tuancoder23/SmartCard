package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

/** Versioned Argon2id hasher with verification support for Task 07 PBKDF2 hashes. */
public final class PasswordHasher {

    static final int ARGON_MEMORY_KIB = 65_536;
    static final int ARGON_ITERATIONS = 3;
    static final int ARGON_PARALLELISM = 1;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private final SecureRandom random;

    public PasswordHasher() {
        this(new SecureRandom());
    }

    PasswordHasher(SecureRandom random) {
        this.random = random;
    }

    public String hash(char[] password) throws DatabaseAccessException {
        validatePassword(password);
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        byte[] derived = argon2(password, salt, ARGON_MEMORY_KIB,
                ARGON_ITERATIONS, ARGON_PARALLELISM);
        try {
            return "$argon2id$v=19$m=" + ARGON_MEMORY_KIB + ",t="
                    + ARGON_ITERATIONS + ",p=" + ARGON_PARALLELISM + "$"
                    + Base64.getEncoder().withoutPadding().encodeToString(salt) + "$"
                    + Base64.getEncoder().withoutPadding().encodeToString(derived);
        } finally {
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(derived, (byte) 0);
        }
    }

    public boolean verify(char[] password, String encoded) throws DatabaseAccessException {
        if (password == null || encoded == null) {
            return false;
        }
        try {
            if (encoded.startsWith("$argon2id$")) {
                return verifyArgon2(password, encoded);
            }
            if (encoded.startsWith("pbkdf2-sha256$")) {
                return verifyPbkdf2(password, encoded);
            }
            return false;
        } catch (RuntimeException | GeneralSecurityException exception) {
            throw new DatabaseAccessException("Password hash trong database không hợp lệ.", exception);
        }
    }

    public boolean needsRehash(String encoded) {
        return encoded == null || !encoded.startsWith("$argon2id$v=19$m="
                + ARGON_MEMORY_KIB + ",t=" + ARGON_ITERATIONS + ",p="
                + ARGON_PARALLELISM + "$");
    }

    private static boolean verifyArgon2(char[] password, String encoded) {
        String[] parts = encoded.split("\\$");
        if (parts.length != 6 || !"argon2id".equals(parts[1]) || !"v=19".equals(parts[2])) {
            return false;
        }
        String[] parameters = parts[3].split(",");
        int memory = Integer.parseInt(parameters[0].substring(2));
        int iterations = Integer.parseInt(parameters[1].substring(2));
        int parallelism = Integer.parseInt(parameters[2].substring(2));
        if (memory < 8 * parallelism || memory > 1_048_576
                || iterations < 1 || iterations > 10
                || parallelism < 1 || parallelism > 16) {
            return false;
        }
        byte[] salt = Base64.getDecoder().decode(parts[4]);
        byte[] expected = Base64.getDecoder().decode(parts[5]);
        if (salt.length < 16 || salt.length > 64 || expected.length != HASH_BYTES) {
            return false;
        }
        byte[] actual = argon2(password, salt, memory, iterations, parallelism);
        try {
            return MessageDigest.isEqual(expected, actual);
        } finally {
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(expected, (byte) 0);
            Arrays.fill(actual, (byte) 0);
        }
    }

    private static boolean verifyPbkdf2(char[] password, String encoded)
            throws GeneralSecurityException {
        String[] parts = encoded.split("\\$");
        if (parts.length != 4) {
            return false;
        }
        int iterations = Integer.parseInt(parts[1]);
        byte[] salt = Base64.getDecoder().decode(parts[2]);
        byte[] expected = Base64.getDecoder().decode(parts[3]);
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, expected.length * 8);
        byte[] actual = null;
        try {
            actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(expected, actual);
        } finally {
            spec.clearPassword();
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(expected, (byte) 0);
            if (actual != null) {
                Arrays.fill(actual, (byte) 0);
            }
        }
    }

    private static byte[] argon2(
            char[] password, byte[] salt, int memory, int iterations, int parallelism) {
        byte[] output = new byte[HASH_BYTES];
        Argon2Parameters parameters = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(memory)
                .withIterations(iterations)
                .withParallelism(parallelism)
                .withSalt(salt)
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(parameters);
        generator.generateBytes(password, output);
        return output;
    }

    private static void validatePassword(char[] password) throws DatabaseAccessException {
        if (password == null || password.length < 8 || password.length > 128) {
            throw new DatabaseAccessException("Mật khẩu phải có từ 8 đến 128 ký tự.");
        }
    }
}

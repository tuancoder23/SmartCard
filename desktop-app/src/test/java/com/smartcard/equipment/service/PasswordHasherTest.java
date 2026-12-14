package com.smartcard.equipment.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {
    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void hashesAndVerifiesArgon2id() throws Exception {
        char[] password = "Correct Horse 123".toCharArray();
        String encoded = hasher.hash(password);
        assertTrue(encoded.startsWith("$argon2id$v=19$"));
        assertTrue(hasher.verify(password, encoded));
        assertFalse(hasher.verify("wrong password".toCharArray(), encoded));
        assertFalse(hasher.needsRehash(encoded));
        Arrays.fill(password, '\0');
    }

    @Test
    void verifiesLegacyPbkdf2AndRequestsUpgrade() throws Exception {
        char[] password = "Legacy Password 123".toCharArray();
        byte[] salt = new byte[16];
        Arrays.fill(salt, (byte) 7);
        PBEKeySpec spec = new PBEKeySpec(password, salt, 210_000, 256);
        byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).getEncoded();
        String encoded = "pbkdf2-sha256$210000$" + Base64.getEncoder().encodeToString(salt)
                + "$" + Base64.getEncoder().encodeToString(derived);
        assertTrue(hasher.verify(password, encoded));
        assertTrue(hasher.needsRehash(encoded));
        spec.clearPassword(); Arrays.fill(password, '\0'); Arrays.fill(derived, (byte) 0);
    }
}


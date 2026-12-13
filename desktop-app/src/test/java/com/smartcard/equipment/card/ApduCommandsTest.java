package com.smartcard.equipment.card;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartcard.equipment.model.StudentPhoto;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.smartcardio.CommandAPDU;
import org.junit.jupiter.api.Test;

class ApduCommandsTest {

    @Test
    void buildsApprovedReadCommands() {
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x10, 0x00, 0x00, 0x08},
                ApduCommands.getCardId().getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x22, 0x00, 0x00, 0x01},
                ApduCommands.getPinRetries().getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x41, 0x00, 0x00, 0x00},
                ApduCommands.readProfile().getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x42, 0x00, 0x00, 0x01},
                ApduCommands.getProfileStatus().getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x53, 0x00, 0x00, 0x08},
                ApduCommands.getPhotoInfo().getBytes());
    }

    @Test
    void buildsApprovedPhotoWriteCommands() {
        StudentPhoto photo = new StudentPhoto(
                new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9},
                128,
                192);
        assertArrayEquals(
                new byte[] {
                    (byte) 0x80, 0x50, 0x00, 0x00, 0x08,
                    0x01, 0x01, 0x00, (byte) 0x80,
                    0x00, (byte) 0xC0, 0x00, 0x04
                },
                ApduCommands.beginPhotoWrite(photo).getBytes());
        assertArrayEquals(
                new byte[] {
                    (byte) 0x80, 0x51, 0x00, 0x00, 0x06,
                    0x00, 0x00,
                    (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9
                },
                ApduCommands.writePhotoChunk(photo.getJpegData(), 0, 4).getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x52, 0x00, 0x00},
                ApduCommands.commitPhoto().getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x55, 0x00, 0x00},
                ApduCommands.deletePhoto().getBytes());
    }

    @Test
    void buildsApprovedPhotoReadChunk() {
        assertArrayEquals(
                new byte[] {
                    (byte) 0x80, 0x54, 0x00, 0x00, 0x03,
                    0x00, 0x00, 0x04, 0x04
                },
                ApduCommands.readPhotoChunk(0, 4).getBytes());
        assertThrows(
                IllegalArgumentException.class,
                () -> ApduCommands.readPhotoChunk(0, 225));
    }

    @Test
    void buildsApprovedRsaCommands() {
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x60, 0x00, 0x00, 0x06},
                ApduCommands.getRsaKeyInfo().getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x61, 0x00, 0x00, 0x00},
                ApduCommands.getRsaModulus().getBytes());
        assertArrayEquals(
                new byte[] {(byte) 0x80, 0x61, 0x01, 0x00, 0x03},
                ApduCommands.getRsaExponent().getBytes());

        byte[] challenge = new byte[ApduCommands.RSA_CHALLENGE_BYTES];
        new SecureRandom().nextBytes(challenge);
        CommandAPDU command = ApduCommands.authenticateChallenge(challenge);
        assertEquals(0x80, command.getCLA());
        assertEquals(0x62, command.getINS());
        assertEquals(32, command.getNc());
        assertEquals(256, command.getNe());
        assertArrayEquals(challenge, command.getData());
    }

    @Test
    void rejectsInvalidRsaChallengeLength() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ApduCommands.authenticateChallenge(new byte[31]));
    }

    @Test
    void encodesRuntimePinWithoutFixtureCredential() {
        char[] pin = randomPin();
        try {
            CommandAPDU command = ApduCommands.verifyPin(pin);
            assertEquals(0x80, command.getCLA());
            assertEquals(0x20, command.getINS());
            assertEquals(6, command.getNc());
            byte[] expected = new byte[pin.length];
            for (int index = 0; index < pin.length; index++) {
                expected[index] = (byte) pin[index];
            }
            assertArrayEquals(expected, command.getData());
            Arrays.fill(expected, (byte) 0x00);
        } finally {
            Arrays.fill(pin, '\0');
        }
    }

    @Test
    void rejectsInvalidPinLength() {
        char[] invalidPin = new char[5];
        try {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> ApduCommands.verifyPin(invalidPin));
        } finally {
            Arrays.fill(invalidPin, '\0');
        }
    }

    private static char[] randomPin() {
        SecureRandom random = new SecureRandom();
        char[] result = new char[6];
        for (int index = 0; index < result.length; index++) {
            result[index] = (char) ('0' + random.nextInt(10));
        }
        return result;
    }
}

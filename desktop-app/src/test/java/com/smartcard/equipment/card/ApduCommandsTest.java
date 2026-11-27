package com.smartcard.equipment.card;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

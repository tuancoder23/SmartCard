package com.smartcard.equipment.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartcard.equipment.model.StudentProfile;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class StudentProfileServiceTest {

    private final StudentProfileService service = new StudentProfileService();

    @Test
    void matchesApprovedVietnameseProfileVector() {
        StudentProfile profile = new StudentProfile(
                "SV001",
                "Nguyễn Văn An",
                LocalDate.of(2004, 1, 15),
                "CNTT-K46");

        byte[] expected = new byte[] {
            0x01,
            0x05, 0x53, 0x56, 0x30, 0x30, 0x31,
            0x10, 0x4E, 0x67, 0x75, 0x79, (byte) 0xE1, (byte) 0xBB,
            (byte) 0x85, 0x6E, 0x20, 0x56, (byte) 0xC4, (byte) 0x83,
            0x6E, 0x20, 0x41, 0x6E,
            0x08, 0x32, 0x30, 0x30, 0x34, 0x30, 0x31, 0x31, 0x35,
            0x08, 0x43, 0x4E, 0x54, 0x54, 0x2D, 0x4B, 0x34, 0x36
        };

        assertArrayEquals(expected, service.encode(profile));

        StudentProfile decoded = service.decode(expected);
        assertEquals(profile.getStudentId(), decoded.getStudentId());
        assertEquals(profile.getFullName(), decoded.getFullName());
        assertEquals(profile.getBirthDate(), decoded.getBirthDate());
        assertEquals(profile.getClassName(), decoded.getClassName());
    }

    @Test
    void rejectsTextBeyondUtf8ByteLimit() {
        StudentProfile profile = new StudentProfile(
                "SV001",
                "ế".repeat(33),
                LocalDate.of(2004, 1, 15),
                "CNTT-K46");

        assertThrows(IllegalArgumentException.class, () -> service.encode(profile));
    }
}

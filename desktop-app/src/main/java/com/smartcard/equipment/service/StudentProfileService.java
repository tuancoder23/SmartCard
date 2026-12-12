package com.smartcard.equipment.service;

import com.smartcard.equipment.model.StudentProfile;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.regex.Pattern;

/** Encodes and decodes the approved Profile v1 format; AES remains on-card. */
public final class StudentProfileService {

    private static final int FORMAT_VERSION = 0x01;
    private static final int MIN_PROFILE_LENGTH = 22;
    private static final int MAX_PROFILE_LENGTH = 123;
    private static final int MAX_STUDENT_ID_BYTES = 14;
    private static final int MAX_FULL_NAME_BYTES = 64;
    private static final int BIRTH_DATE_BYTES = 8;
    private static final int MAX_CLASS_NAME_BYTES = 32;
    private static final Pattern STUDENT_ID_PATTERN =
            Pattern.compile("SV[0-9]{5,12}");
    private static final int MINIMUM_AGE = 16;
    private static final int MAXIMUM_AGE = 100;

    private final Clock clock;

    public StudentProfileService() {
        this(Clock.systemDefaultZone());
    }

    StudentProfileService(Clock clock) {
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
    }

    public byte[] encode(StudentProfile profile) {
        byte[] studentId = encodeStudentId(profile.getStudentId());
        byte[] fullName = encodeText(
                profile.getFullName(),
                MAX_FULL_NAME_BYTES,
                "Họ tên");
        validateBirthDate(profile.getBirthDate());
        byte[] birthDate = DateTimeFormatter.BASIC_ISO_DATE
                .format(profile.getBirthDate())
                .getBytes(StandardCharsets.US_ASCII);
        byte[] className = encodeText(
                profile.getClassName(),
                MAX_CLASS_NAME_BYTES,
                "Lớp");

        int totalLength = 5 + studentId.length + fullName.length
                + BIRTH_DATE_BYTES + className.length;
        if (totalLength < MIN_PROFILE_LENGTH || totalLength > MAX_PROFILE_LENGTH) {
            throw new IllegalArgumentException(
                    "Hồ sơ phải có độ dài từ 22 đến 123 byte UTF-8.");
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream(totalLength);
        output.write(FORMAT_VERSION);
        writeField(output, studentId);
        writeField(output, fullName);
        writeField(output, birthDate);
        writeField(output, className);
        return output.toByteArray();
    }

    public StudentProfile decode(byte[] payload) {
        if (payload == null || payload.length < MIN_PROFILE_LENGTH
                || payload.length > MAX_PROFILE_LENGTH) {
            throw new IllegalArgumentException("Độ dài Profile v1 không hợp lệ.");
        }

        int cursor = 0;
        if (unsigned(payload[cursor++]) != FORMAT_VERSION) {
            throw new IllegalArgumentException("Phiên bản hồ sơ không được hỗ trợ.");
        }

        byte[] studentIdBytes = readField(
                payload, cursor, MAX_STUDENT_ID_BYTES, "Mã sinh viên");
        cursor += 1 + studentIdBytes.length;
        String studentId = new String(studentIdBytes, StandardCharsets.US_ASCII);
        if (!STUDENT_ID_PATTERN.matcher(studentId).matches()) {
            throw new IllegalArgumentException("Mã sinh viên trong thẻ không hợp lệ.");
        }

        byte[] fullNameBytes = readField(
                payload, cursor, MAX_FULL_NAME_BYTES, "Họ tên");
        cursor += 1 + fullNameBytes.length;
        String fullName = decodeText(fullNameBytes, "Họ tên");

        byte[] birthDateBytes = readField(
                payload, cursor, BIRTH_DATE_BYTES, "Ngày sinh");
        if (birthDateBytes.length != BIRTH_DATE_BYTES) {
            throw new IllegalArgumentException("Ngày sinh phải có đúng 8 byte.");
        }
        cursor += 1 + birthDateBytes.length;
        LocalDate birthDate;
        try {
            birthDate = LocalDate.parse(
                    new String(birthDateBytes, StandardCharsets.US_ASCII),
                    DateTimeFormatter.BASIC_ISO_DATE);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Ngày sinh trong thẻ không hợp lệ.");
        }
        validateBirthDate(birthDate);

        byte[] classNameBytes = readField(
                payload, cursor, MAX_CLASS_NAME_BYTES, "Lớp");
        cursor += 1 + classNameBytes.length;
        if (cursor != payload.length) {
            throw new IllegalArgumentException("Hồ sơ chứa dữ liệu thừa.");
        }

        return new StudentProfile(
                studentId,
                fullName,
                birthDate,
                decodeText(classNameBytes, "Lớp"));
    }

    private static byte[] encodeStudentId(String value) {
        if (!STUDENT_ID_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Mã sinh viên phải bắt đầu bằng 'SV' và theo sau bởi 5 đến 12 chữ số.");
        }
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private void validateBirthDate(LocalDate birthDate) {
        LocalDate today = LocalDate.now(clock);
        if (birthDate.isAfter(today)) {
            throw new IllegalArgumentException("Ngày sinh không được ở tương lai.");
        }
        int age = Period.between(birthDate, today).getYears();
        if (age < MINIMUM_AGE) {
            throw new IllegalArgumentException("Sinh viên phải đủ 16 tuổi.");
        }
        if (age > MAXIMUM_AGE) {
            throw new IllegalArgumentException("Tuổi sinh viên không được vượt quá 100.");
        }
    }

    private static byte[] encodeText(String value, int maximumBytes, String fieldName) {
        if (value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " không được để trống.");
        }
        rejectAsciiControls(value, fieldName);
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value));
            byte[] result = new byte[encoded.remaining()];
            encoded.get(result);
            if (result.length == 0 || result.length > maximumBytes) {
                throw new IllegalArgumentException(
                        fieldName + " vượt giới hạn " + maximumBytes + " byte UTF-8.");
            }
            return result;
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException(fieldName + " không phải UTF-8 hợp lệ.");
        }
    }

    private static String decodeText(byte[] value, String fieldName) {
        try {
            String decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(value))
                    .toString();
            rejectAsciiControls(decoded, fieldName);
            return decoded;
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException(fieldName + " trong thẻ không phải UTF-8 hợp lệ.");
        }
    }

    private static void rejectAsciiControls(String value, String fieldName) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character < 0x20 || character == 0x7F) {
                throw new IllegalArgumentException(
                        fieldName + " chứa ký tự điều khiển không hợp lệ.");
            }
        }
    }

    private static byte[] readField(
            byte[] payload,
            int offset,
            int maximumLength,
            String fieldName) {
        if (offset >= payload.length) {
            throw new IllegalArgumentException("Thiếu trường " + fieldName + ".");
        }
        int length = unsigned(payload[offset]);
        int dataOffset = offset + 1;
        if (length == 0 || length > maximumLength
                || dataOffset + length > payload.length) {
            throw new IllegalArgumentException("Độ dài trường " + fieldName + " không hợp lệ.");
        }
        return Arrays.copyOfRange(payload, dataOffset, dataOffset + length);
    }

    private static void writeField(ByteArrayOutputStream output, byte[] value) {
        output.write(value.length);
        output.write(value, 0, value.length);
    }

    private static int unsigned(byte value) {
        return value & 0xFF;
    }
}

package equipmentcard;

/** Validation for the approved Profile v1 binary representation. */
final class ProfileCodec {

    static final byte FORMAT_VERSION = (byte) 0x01;
    static final short MIN_PROFILE_LENGTH = (short) 16;
    static final short MAX_PROFILE_LENGTH = (short) 125;

    private static final short MAX_STUDENT_ID_LENGTH = (short) 16;
    private static final short MAX_FULL_NAME_LENGTH = (short) 64;
    private static final short BIRTH_DATE_LENGTH = (short) 8;
    private static final short MAX_CLASS_NAME_LENGTH = (short) 32;

    private ProfileCodec() {
    }

    static boolean isValid(byte[] buffer, short offset, short length) {
        if (length < MIN_PROFILE_LENGTH || length > MAX_PROFILE_LENGTH) {
            return false;
        }

        short endOffset = (short) (offset + length);
        short cursor = offset;
        if (buffer[cursor++] != FORMAT_VERSION) {
            return false;
        }

        if (cursor >= endOffset) {
            return false;
        }
        short studentIdLength = unsignedByte(buffer[cursor++]);
        if (studentIdLength <= (short) 0 ||
            studentIdLength > MAX_STUDENT_ID_LENGTH ||
            (short) (cursor + studentIdLength) > endOffset ||
            !isValidStudentId(buffer, cursor, studentIdLength)) {
            return false;
        }
        cursor = (short) (cursor + studentIdLength);

        if (cursor >= endOffset) {
            return false;
        }
        short fullNameLength = unsignedByte(buffer[cursor++]);
        if (fullNameLength <= (short) 0 ||
            fullNameLength > MAX_FULL_NAME_LENGTH ||
            (short) (cursor + fullNameLength) > endOffset ||
            !isValidUtf8Text(buffer, cursor, fullNameLength)) {
            return false;
        }
        cursor = (short) (cursor + fullNameLength);

        if (cursor >= endOffset) {
            return false;
        }
        short birthDateLength = unsignedByte(buffer[cursor++]);
        if (birthDateLength != BIRTH_DATE_LENGTH ||
            (short) (cursor + birthDateLength) > endOffset ||
            !isValidBirthDate(buffer, cursor)) {
            return false;
        }
        cursor = (short) (cursor + birthDateLength);

        if (cursor >= endOffset) {
            return false;
        }
        short classNameLength = unsignedByte(buffer[cursor++]);
        return classNameLength > (short) 0 &&
               classNameLength <= MAX_CLASS_NAME_LENGTH &&
               (short) (cursor + classNameLength) == endOffset &&
               isValidUtf8Text(buffer, cursor, classNameLength);
    }

    private static boolean isValidStudentId(
            byte[] buffer,
            short offset,
            short length) {
        short endOffset = (short) (offset + length);
        while (offset < endOffset) {
            byte value = buffer[offset++];
            boolean isUppercase =
                value >= (byte) 0x41 && value <= (byte) 0x5A;
            boolean isLowercase =
                value >= (byte) 0x61 && value <= (byte) 0x7A;
            boolean isDigit =
                value >= (byte) 0x30 && value <= (byte) 0x39;
            if (!isUppercase && !isLowercase && !isDigit &&
                value != (byte) 0x2D && value != (byte) 0x5F) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidUtf8Text(
            byte[] buffer,
            short offset,
            short length) {
        short endOffset = (short) (offset + length);
        while (offset < endOffset) {
            short first = unsignedByte(buffer[offset]);
            if (first <= (short) 0x7F) {
                if (first < (short) 0x20 || first == (short) 0x7F) {
                    return false;
                }
                offset++;
            } else if (first >= (short) 0xC2 &&
                       first <= (short) 0xDF) {
                if ((short) (offset + 1) >= endOffset ||
                    !isUtf8Continuation(buffer[(short) (offset + 1)])) {
                    return false;
                }
                offset += (short) 2;
            } else if (first >= (short) 0xE0 &&
                       first <= (short) 0xEF) {
                if ((short) (offset + 2) >= endOffset) {
                    return false;
                }
                short second = unsignedByte(buffer[(short) (offset + 1)]);
                if (!isUtf8Continuation(buffer[(short) (offset + 1)]) ||
                    !isUtf8Continuation(buffer[(short) (offset + 2)]) ||
                    (first == (short) 0xE0 && second < (short) 0xA0) ||
                    (first == (short) 0xED && second > (short) 0x9F) ||
                    (first != (short) 0xE0 &&
                     first != (short) 0xED &&
                     (second < (short) 0x80 || second > (short) 0xBF))) {
                    return false;
                }
                offset += (short) 3;
            } else if (first >= (short) 0xF0 &&
                       first <= (short) 0xF4) {
                if ((short) (offset + 3) >= endOffset) {
                    return false;
                }
                short second = unsignedByte(buffer[(short) (offset + 1)]);
                if (!isUtf8Continuation(buffer[(short) (offset + 1)]) ||
                    !isUtf8Continuation(buffer[(short) (offset + 2)]) ||
                    !isUtf8Continuation(buffer[(short) (offset + 3)]) ||
                    (first == (short) 0xF0 && second < (short) 0x90) ||
                    (first == (short) 0xF4 && second > (short) 0x8F) ||
                    (first != (short) 0xF0 &&
                     first != (short) 0xF4 &&
                     (second < (short) 0x80 || second > (short) 0xBF))) {
                    return false;
                }
                offset += (short) 4;
            } else {
                return false;
            }
        }
        return true;
    }

    private static boolean isUtf8Continuation(byte value) {
        short unsignedValue = unsignedByte(value);
        return unsignedValue >= (short) 0x80 &&
               unsignedValue <= (short) 0xBF;
    }

    private static boolean isValidBirthDate(byte[] buffer, short offset) {
        short cursor = offset;
        short endOffset = (short) (offset + BIRTH_DATE_LENGTH);
        while (cursor < endOffset) {
            if (buffer[cursor] < (byte) 0x30 ||
                buffer[cursor] > (byte) 0x39) {
                return false;
            }
            cursor++;
        }

        short year = (short) (
            digit(buffer[offset]) * 1000 +
            digit(buffer[(short) (offset + 1)]) * 100 +
            digit(buffer[(short) (offset + 2)]) * 10 +
            digit(buffer[(short) (offset + 3)])
        );
        short month = (short) (
            digit(buffer[(short) (offset + 4)]) * 10 +
            digit(buffer[(short) (offset + 5)])
        );
        short day = (short) (
            digit(buffer[(short) (offset + 6)]) * 10 +
            digit(buffer[(short) (offset + 7)])
        );

        if (year == (short) 0 || month < (short) 1 ||
            month > (short) 12 || day < (short) 1) {
            return false;
        }

        short maxDay;
        if (month == (short) 2) {
            boolean leapYear =
                (short) (year % (short) 4) == (short) 0 &&
                ((short) (year % (short) 100) != (short) 0 ||
                 (short) (year % (short) 400) == (short) 0);
            maxDay = leapYear ? (short) 29 : (short) 28;
        } else if (month == (short) 4 || month == (short) 6 ||
                   month == (short) 9 || month == (short) 11) {
            maxDay = (short) 30;
        } else {
            maxDay = (short) 31;
        }
        return day <= maxDay;
    }

    private static short digit(byte value) {
        return (short) (value - (byte) 0x30);
    }

    private static short unsignedByte(byte value) {
        return (short) (value & 0x00FF);
    }
}

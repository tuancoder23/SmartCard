package equipmentcard;

/** Incremental baseline-JPEG structure and SOF dimension validator. */
final class JpegValidator {

    private static final byte STATE_SOI_FIRST = (byte) 0;
    private static final byte STATE_SOI_SECOND = (byte) 1;
    private static final byte STATE_MARKER_PREFIX = (byte) 2;
    private static final byte STATE_MARKER_CODE = (byte) 3;
    private static final byte STATE_LENGTH_HIGH = (byte) 4;
    private static final byte STATE_LENGTH_LOW = (byte) 5;
    private static final byte STATE_SEGMENT_DATA = (byte) 6;
    private static final byte STATE_SCAN_DATA = (byte) 7;
    private static final byte STATE_COMPLETE = (byte) 8;
    private static final byte STATE_INVALID = (byte) 9;

    private static final byte MARKER_SOF0 = (byte) 0xC0;
    private static final byte MARKER_SOS = (byte) 0xDA;
    private static final short EXPECTED_WIDTH = (short) 128;
    private static final short EXPECTED_HEIGHT = (short) 192;

    private byte state;
    private byte marker;
    private short segmentLength;
    private short segmentRemaining;
    private short segmentPosition;
    private short frameWidth;
    private short frameHeight;
    private byte samplePrecision;
    private boolean dimensionsFound;
    private boolean scanFound;
    private boolean scanMarkerPrefix;

    JpegValidator() {
        reset();
    }

    void reset() {
        state = STATE_SOI_FIRST;
        marker = (byte) 0;
        segmentLength = (short) 0;
        segmentRemaining = (short) 0;
        segmentPosition = (short) 0;
        frameWidth = (short) 0;
        frameHeight = (short) 0;
        samplePrecision = (byte) 0;
        dimensionsFound = false;
        scanFound = false;
        scanMarkerPrefix = false;
    }

    boolean accept(byte[] buffer, short offset, short length) {
        short endOffset = (short) (offset + length);
        while (offset < endOffset && state != STATE_INVALID) {
            acceptByte(buffer[offset++]);
        }
        return state != STATE_INVALID;
    }

    boolean isComplete() {
        return state == STATE_COMPLETE && dimensionsFound && scanFound;
    }

    private void acceptByte(byte value) {
        switch (state) {
            case STATE_SOI_FIRST:
                state = value == (byte) 0xFF
                    ? STATE_SOI_SECOND : STATE_INVALID;
                return;
            case STATE_SOI_SECOND:
                state = value == (byte) 0xD8
                    ? STATE_MARKER_PREFIX : STATE_INVALID;
                return;
            case STATE_MARKER_PREFIX:
                state = value == (byte) 0xFF
                    ? STATE_MARKER_CODE : STATE_INVALID;
                return;
            case STATE_MARKER_CODE:
                acceptMarker(value);
                return;
            case STATE_LENGTH_HIGH:
                segmentLength = (short) ((short) (value & 0x00FF) << 8);
                state = STATE_LENGTH_LOW;
                return;
            case STATE_LENGTH_LOW:
                segmentLength |= (short) (value & 0x00FF);
                if (segmentLength < (short) 2) {
                    state = STATE_INVALID;
                    return;
                }
                segmentRemaining = (short) (segmentLength - 2);
                segmentPosition = (short) 0;
                if (marker == MARKER_SOF0 && segmentLength < (short) 8) {
                    state = STATE_INVALID;
                } else if (marker == MARKER_SOS &&
                           (segmentLength < (short) 6 || !dimensionsFound)) {
                    state = STATE_INVALID;
                } else if (segmentRemaining == (short) 0) {
                    finishSegment();
                } else {
                    state = STATE_SEGMENT_DATA;
                }
                return;
            case STATE_SEGMENT_DATA:
                acceptSegmentByte(value);
                return;
            case STATE_SCAN_DATA:
                acceptScanByte(value);
                return;
            case STATE_COMPLETE:
            default:
                state = STATE_INVALID;
        }
    }

    private void acceptMarker(byte value) {
        if (value == (byte) 0xFF) {
            return;
        }
        if (value == (byte) 0x00 || value == (byte) 0xD8 ||
            value == (byte) 0xD9 || value == (byte) 0x01 ||
            (value >= (byte) 0xD0 && value <= (byte) 0xD7)) {
            state = STATE_INVALID;
            return;
        }
        marker = value;
        segmentLength = (short) 0;
        state = STATE_LENGTH_HIGH;
    }

    private void acceptSegmentByte(byte value) {
        if (marker == MARKER_SOF0) {
            if (segmentPosition == (short) 0) {
                samplePrecision = value;
            } else if (segmentPosition == (short) 1) {
                frameHeight = (short) ((short) (value & 0x00FF) << 8);
            } else if (segmentPosition == (short) 2) {
                frameHeight |= (short) (value & 0x00FF);
            } else if (segmentPosition == (short) 3) {
                frameWidth = (short) ((short) (value & 0x00FF) << 8);
            } else if (segmentPosition == (short) 4) {
                frameWidth |= (short) (value & 0x00FF);
            }
        }
        segmentPosition++;
        segmentRemaining--;
        if (segmentRemaining == (short) 0) {
            finishSegment();
        }
    }

    private void finishSegment() {
        if (marker == MARKER_SOF0) {
            if (samplePrecision != (byte) 8 ||
                frameWidth != EXPECTED_WIDTH ||
                frameHeight != EXPECTED_HEIGHT) {
                state = STATE_INVALID;
                return;
            }
            dimensionsFound = true;
        }
        if (marker == MARKER_SOS) {
            scanFound = true;
            scanMarkerPrefix = false;
            state = STATE_SCAN_DATA;
        } else {
            state = STATE_MARKER_PREFIX;
        }
    }

    private void acceptScanByte(byte value) {
        if (!scanMarkerPrefix) {
            if (value == (byte) 0xFF) {
                scanMarkerPrefix = true;
            }
            return;
        }
        if (value == (byte) 0x00 ||
            (value >= (byte) 0xD0 && value <= (byte) 0xD7)) {
            scanMarkerPrefix = false;
        } else if (value == (byte) 0xFF) {
            scanMarkerPrefix = true;
        } else if (value == (byte) 0xD9) {
            scanMarkerPrefix = false;
            state = STATE_COMPLETE;
        } else {
            state = STATE_INVALID;
        }
    }
}

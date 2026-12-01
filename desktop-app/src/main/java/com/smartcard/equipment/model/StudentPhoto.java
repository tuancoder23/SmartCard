package com.smartcard.equipment.model;

import java.util.Arrays;

/** Immutable normalized JPEG photo stored in Photo v1. */
public final class StudentPhoto {

    private final byte[] jpegData;
    private final int width;
    private final int height;

    public StudentPhoto(byte[] jpegData, int width, int height) {
        if (jpegData == null || jpegData.length == 0) {
            throw new IllegalArgumentException("Dữ liệu ảnh không được để trống.");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Kích thước ảnh không hợp lệ.");
        }
        this.jpegData = Arrays.copyOf(jpegData, jpegData.length);
        this.width = width;
        this.height = height;
    }

    public byte[] getJpegData() {
        return Arrays.copyOf(jpegData, jpegData.length);
    }

    public int getDataLength() {
        return jpegData.length;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }
}

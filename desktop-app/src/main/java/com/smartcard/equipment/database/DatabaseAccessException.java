package com.smartcard.equipment.database;

/** Database failure with a message safe to present in the desktop UI. */
public final class DatabaseAccessException extends Exception {

    public DatabaseAccessException(String message) {
        super(message);
    }

    public DatabaseAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}

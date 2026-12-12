package com.smartcard.equipment.database;

/** Safe database/configuration failure suitable for presentation in the UI. */
public final class StudentRegistryException extends Exception {

    StudentRegistryException(String message) {
        super(message);
    }

    StudentRegistryException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.smartcard.equipment.card;

/** Safe, user-facing failure from PC/SC transport or an APDU status word. */
public final class CardOperationException extends Exception {

    private final Integer statusWord;
    private final boolean transportFailure;

    private CardOperationException(
            String message,
            Throwable cause,
            Integer statusWord,
            boolean transportFailure) {
        super(message, cause);
        this.statusWord = statusWord;
        this.transportFailure = transportFailure;
    }

    public static CardOperationException transport(String message, Throwable cause) {
        return new CardOperationException(message, cause, null, true);
    }

    public static CardOperationException state(String message) {
        return new CardOperationException(message, null, null, false);
    }

    public static CardOperationException status(String operation, int statusWord) {
        String message = operation + ": " + ApduResponse.describeStatus(statusWord)
                + " (SW=" + String.format("%04X", statusWord) + ")";
        return new CardOperationException(message, null, statusWord, false);
    }

    public Integer getStatusWord() {
        return statusWord;
    }

    public boolean isTransportFailure() {
        return transportFailure;
    }
}

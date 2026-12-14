package com.smartcard.equipment.security;

public record BorrowAuthorizationContext(
        long studentId,
        String studentCode,
        byte[] cardId,
        BorrowAuthorization evidence) {
    public BorrowAuthorizationContext { cardId = cardId.clone(); }
    @Override public byte[] cardId() { return cardId.clone(); }
    public void invalidate() { evidence.invalidate(); }
}


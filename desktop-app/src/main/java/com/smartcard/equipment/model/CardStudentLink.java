package com.smartcard.equipment.model;

public record CardStudentLink(long studentId, String studentCode, byte[] cardId) {
    public CardStudentLink {
        cardId = cardId.clone();
    }
    @Override public byte[] cardId() { return cardId.clone(); }
}


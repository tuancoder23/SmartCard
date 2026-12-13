package com.smartcard.equipment.model;

/** One physical equipment unit with a unique inventory code. */
public record Equipment(
        Long id,
        String equipmentCode,
        String equipmentName,
        String category,
        String description,
        String status) {
}

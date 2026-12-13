package com.smartcard.equipment.model;

import java.time.LocalDateTime;

/** Equipment item belonging to a loan. */
public record LoanItem(
        Long id,
        Long equipmentId,
        String equipmentCode,
        String equipmentName,
        String status,
        LocalDateTime returnedAt) {
}

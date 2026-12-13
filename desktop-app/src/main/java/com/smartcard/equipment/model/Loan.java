package com.smartcard.equipment.model;

import java.time.LocalDateTime;

/** Loan header for one student and one or more equipment items. */
public record Loan(
        Long id,
        String loanCode,
        String studentCode,
        String studentName,
        String handledBy,
        LocalDateTime borrowedAt,
        LocalDateTime dueAt,
        LocalDateTime returnedAt,
        String status,
        int itemCount,
        int outstandingCount) {
}

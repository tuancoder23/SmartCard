package com.smartcard.equipment.model;

import java.time.LocalDate;

/** Centrally managed student record. */
public record Student(
        Long id,
        String studentCode,
        String fullName,
        LocalDate birthDate,
        String className,
        String status) {
}

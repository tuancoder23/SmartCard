package com.smartcard.equipment.model;

import java.time.LocalDateTime;

public record SecurityAuditEntry(
        long id,
        String actorUsername,
        String attemptedUsername,
        String eventType,
        String outcome,
        String reasonCode,
        String targetType,
        String targetId,
        LocalDateTime occurredAt) {
}


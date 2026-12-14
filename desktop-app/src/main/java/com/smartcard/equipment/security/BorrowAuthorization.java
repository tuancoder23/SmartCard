package com.smartcard.equipment.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

/** One-use, operation-scoped proof created only after RSA and PIN both succeed. */
public final class BorrowAuthorization {

    public static final Duration MAX_AGE = Duration.ofSeconds(60);
    private final String id = UUID.randomUUID().toString();
    private final String sessionId;
    private final long actorUserId;
    private final long studentId;
    private final byte[] cardId;
    private final Instant expiresAt;
    private boolean consumed;

    public BorrowAuthorization(
            String sessionId,
            long actorUserId,
            long studentId,
            byte[] cardId,
            Clock clock) {
        if (cardId == null || cardId.length != 8) {
            throw new IllegalArgumentException("Card ID phải có đúng 8 byte.");
        }
        this.sessionId = sessionId;
        this.actorUserId = actorUserId;
        this.studentId = studentId;
        this.cardId = cardId.clone();
        this.expiresAt = clock.instant().plus(MAX_AGE);
    }

    public synchronized void consume(
            String expectedSessionId,
            long expectedActor,
            long expectedStudent,
            byte[] expectedCard,
            Clock clock) {
        if (consumed) {
            throw new SecurityException("Bằng chứng Smart Card đã được sử dụng.");
        }
        if (clock.instant().isAfter(expiresAt)) {
            invalidate();
            throw new SecurityException("Bằng chứng Smart Card đã hết hạn 60 giây.");
        }
        if (!sessionId.equals(expectedSessionId)
                || actorUserId != expectedActor
                || studentId != expectedStudent
                || !Arrays.equals(cardId, expectedCard)) {
            invalidate();
            throw new SecurityException("Bằng chứng không thuộc đúng phiên, sinh viên hoặc thẻ.");
        }
        consumed = true;
        Arrays.fill(cardId, (byte) 0);
    }

    public synchronized void invalidate() {
        consumed = true;
        Arrays.fill(cardId, (byte) 0);
    }

    public String id() {
        return id;
    }
}

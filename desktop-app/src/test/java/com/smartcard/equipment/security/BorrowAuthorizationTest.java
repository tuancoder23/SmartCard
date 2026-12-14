package com.smartcard.equipment.security;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class BorrowAuthorizationTest {
    private static final Instant START = Instant.parse("2026-12-14T10:00:00Z");
    private static final byte[] CARD = {1,2,3,4,5,6,7,8};

    @Test
    void evidenceIsBoundAndOneUse() {
        Clock clock = Clock.fixed(START, ZoneOffset.UTC);
        BorrowAuthorization evidence = new BorrowAuthorization("session", 10, 20, CARD, clock);
        evidence.consume("session", 10, 20, CARD, clock);
        assertThrows(SecurityException.class,
                () -> evidence.consume("session", 10, 20, CARD, clock));
    }

    @Test
    void evidenceExpiresAfterSixtySeconds() {
        BorrowAuthorization evidence = new BorrowAuthorization("session", 10, 20, CARD,
                Clock.fixed(START, ZoneOffset.UTC));
        Clock expired = Clock.fixed(START.plusSeconds(61), ZoneOffset.UTC);
        assertThrows(SecurityException.class,
                () -> evidence.consume("session", 10, 20, CARD, expired));
    }

    @Test
    void mismatchInvalidatesEvidence() {
        Clock clock = Clock.fixed(START, ZoneOffset.UTC);
        BorrowAuthorization evidence = new BorrowAuthorization("session", 10, 20, CARD, clock);
        assertThrows(SecurityException.class,
                () -> evidence.consume("other", 10, 20, CARD, clock));
        assertThrows(SecurityException.class,
                () -> evidence.consume("session", 10, 20, CARD, clock));
    }
}


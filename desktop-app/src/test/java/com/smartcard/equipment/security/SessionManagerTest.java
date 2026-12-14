package com.smartcard.equipment.security;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SessionManagerTest {
    @Test
    void logoutClearsIdentityAndChangesSession() {
        SessionManager sessions = new SessionManager();
        AuthenticatedUser user = new AuthenticatedUser(1, "student", "Student",
                Role.STUDENT, 2L, "SV12345");
        sessions.start(user);
        String first = sessions.requireSessionId();
        sessions.clear();
        assertThrows(SecurityException.class, sessions::requireUser);
        sessions.start(user);
        assertNotEquals(first, sessions.requireSessionId());
    }
}

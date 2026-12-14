package com.smartcard.equipment.security;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.repository.SecurityAuditRepository;

public final class SessionService {
    private final SessionManager sessions;
    private final SecurityAuditRepository audit;

    public SessionService(SessionManager sessions) {
        this(sessions, new SecurityAuditRepository());
    }

    public SessionService(SessionManager sessions, SecurityAuditRepository audit) {
        this.sessions = sessions;
        this.audit = audit;
    }

    public void logout() throws DatabaseAccessException {
        AuthenticatedUser user = sessions.currentUser().orElse(null);
        sessions.clear();
        if (user != null) {
            audit.record(user.id(), user.username(), "LOGOUT", "SUCCESS", null,
                    "SESSION", null, null);
        }
    }
}


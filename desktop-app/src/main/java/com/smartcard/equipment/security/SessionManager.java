package com.smartcard.equipment.security;

import java.util.Optional;
import java.util.UUID;

/** Process-local session; changing or clearing it invalidates operation evidence. */
public final class SessionManager {

    private AuthenticatedUser user;
    private String sessionId;

    public synchronized void start(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null) {
            throw new IllegalArgumentException("Thiếu người dùng đã xác thực.");
        }
        user = authenticatedUser;
        sessionId = UUID.randomUUID().toString();
    }

    public synchronized Optional<AuthenticatedUser> currentUser() {
        return Optional.ofNullable(user);
    }

    public synchronized AuthenticatedUser requireUser() {
        if (user == null) {
            throw new SecurityException("Phiên đăng nhập không còn hiệu lực.");
        }
        return user;
    }

    public synchronized String requireSessionId() {
        requireUser();
        return sessionId;
    }

    public synchronized void clear() {
        user = null;
        sessionId = null;
    }
}


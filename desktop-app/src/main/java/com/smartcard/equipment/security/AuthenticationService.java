package com.smartcard.equipment.security;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.UserCredential;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.repository.UserRepository;
import com.smartcard.equipment.service.PasswordHasher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Username/password authentication, PBKDF2 upgrade and process-local throttling. */
public final class AuthenticationService {
    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(5);
    private final UserRepository users;
    private final SecurityAuditRepository audit;
    private final PasswordHasher passwords;
    private final Clock clock;
    private final Map<String, FailureState> failures = new HashMap<>();

    public AuthenticationService() {
        this(new UserRepository(), new SecurityAuditRepository(), new PasswordHasher(), Clock.systemUTC());
    }

    public AuthenticationService(UserRepository users, SecurityAuditRepository audit,
            PasswordHasher passwords, Clock clock) {
        this.users = users;
        this.audit = audit;
        this.passwords = passwords;
        this.clock = clock;
    }

    public AuthenticatedUser login(String usernameInput, char[] password)
            throws DatabaseAccessException {
        String username = usernameInput == null ? null : usernameInput.trim();
        try {
            try {
                username = normalizeUsername(username);
            } catch (AuthenticationException exception) {
                audit.record(null, username, "LOGIN", "REJECTED",
                        exception.getReasonCode(), "USER", username, null);
                throw exception;
            }
            try {
                enforceThrottle(username);
            } catch (AuthenticationException exception) {
                record(null, username, "LOGIN", "REJECTED", exception.getReasonCode(), null);
                throw exception;
            }
            Optional<UserCredential> found = users.findCredential(username);
            if (found.isEmpty() || !passwords.verify(password, found.get().passwordHash())) {
                registerFailure(username);
                record(null, username, "LOGIN", "REJECTED", "BAD_CREDENTIALS", null);
                throw new AuthenticationException("BAD_CREDENTIALS", "Username hoặc mật khẩu không đúng.");
            }
            UserCredential credential = found.get();
            if (!"ACTIVE".equals(credential.status())) {
                registerFailure(username);
                record(credential.id(), username, "LOGIN", "REJECTED", "ACCOUNT_DISABLED", null);
                throw new AuthenticationException("ACCOUNT_DISABLED", "Tài khoản đã bị vô hiệu hóa.");
            }
            if (passwords.needsRehash(credential.passwordHash())) {
                users.updatePasswordHash(credential.id(), credential.passwordHash(), passwords.hash(password));
            }
            if ("STUDENT".equals(credential.role()) && credential.studentId() == null) {
                clearFailures(username);
                record(credential.id(), username, "LOGIN", "REJECTED", "STUDENT_LINK_REQUIRED", null);
                throw new AuthenticationException("STUDENT_LINK_REQUIRED",
                        "Mật khẩu đúng nhưng tài khoản cần Admin liên kết với sinh viên.");
            }
            AuthenticatedUser authenticated = toAuthenticated(credential);
            clearFailures(username);
            record(credential.id(), username, "LOGIN", "SUCCESS", null, null);
            return authenticated;
        } finally {
            if (password != null) Arrays.fill(password, '\0');
        }
    }

    private synchronized void enforceThrottle(String username) throws AuthenticationException {
        FailureState state = failures.get(key(username));
        if (state == null || state.lockedUntil == null) return;
        if (clock.instant().isBefore(state.lockedUntil)) {
            throw new AuthenticationException("LOGIN_RATE_LIMITED",
                    "Đăng nhập tạm khóa do thử sai liên tiếp. Hãy thử lại sau.");
        }
        failures.remove(key(username));
    }

    private synchronized void registerFailure(String username) {
        String key = key(username);
        FailureState previous = failures.getOrDefault(key, new FailureState(0, null));
        int count = previous.count + 1;
        failures.put(key, new FailureState(count,
                count >= MAX_FAILURES ? clock.instant().plus(LOCK_TIME) : null));
    }

    private synchronized void clearFailures(String username) { failures.remove(key(username)); }
    private static String key(String username) { return username.toLowerCase(Locale.ROOT); }

    private void record(Long actor, String username, String event, String outcome,
            String reason, String details) throws DatabaseAccessException {
        audit.record(actor, username, event, outcome, reason, "USER", username, details);
    }

    static AuthenticatedUser toAuthenticated(UserCredential value) {
        return new AuthenticatedUser(value.id(), value.username(), value.displayName(),
                Role.parse(value.role()), value.studentId(), value.studentCode());
    }

    private static String normalizeUsername(String value) throws AuthenticationException {
        if (value == null || !value.trim().matches("[A-Za-z0-9][A-Za-z0-9._-]{2,63}")) {
            throw new AuthenticationException("BAD_CREDENTIALS", "Username hoặc mật khẩu không đúng.");
        }
        return value.trim();
    }

    private record FailureState(int count, Instant lockedUntil) { }
}


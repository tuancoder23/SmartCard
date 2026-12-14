package com.smartcard.equipment.security;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.UserCredential;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.repository.UserRepository;
import java.util.EnumSet;
import java.util.Map;

/** Revalidates account state and role in MySQL before every secured service operation. */
public final class AuthorizationService {
    private static final Map<Role, EnumSet<Permission>> GRANTS = Map.of(
            Role.ADMIN, EnumSet.allOf(Permission.class),
            Role.STAFF, EnumSet.of(Permission.VIEW_STUDENTS, Permission.MANAGE_EQUIPMENT,
                    Permission.VIEW_EQUIPMENT, Permission.BORROW_FOR_STUDENT,
                    Permission.RETURN_EQUIPMENT, Permission.VIEW_ALL_LOANS),
            Role.STUDENT, EnumSet.of(Permission.VIEW_EQUIPMENT, Permission.BORROW_FOR_SELF,
                    Permission.VIEW_OWN_LOANS, Permission.VIEW_OWN_PROFILE));
    private final SessionManager sessions;
    private final UserRepository users;
    private final SecurityAuditRepository audit;

    public AuthorizationService(SessionManager sessions) {
        this(sessions, new UserRepository(), new SecurityAuditRepository());
    }

    public AuthorizationService(SessionManager sessions, UserRepository users,
            SecurityAuditRepository audit) {
        this.sessions = sessions;
        this.users = users;
        this.audit = audit;
    }

    public AuthenticatedUser require(Permission permission) throws DatabaseAccessException {
        AuthenticatedUser sessionUser;
        try {
            sessionUser = sessions.requireUser();
        } catch (SecurityException exception) {
            throw new AccessDeniedException(exception.getMessage());
        }
        UserCredential current = users.findCredentialById(sessionUser.id()).orElse(null);
        String reason = null;
        if (current == null || !"ACTIVE".equals(current.status())) reason = "ACCOUNT_INACTIVE";
        else if (!current.role().equals(sessionUser.role().name())
                || !java.util.Objects.equals(current.studentId(), sessionUser.studentId())) {
            reason = "SESSION_IDENTITY_CHANGED";
        } else if (!GRANTS.get(sessionUser.role()).contains(permission)) reason = "PERMISSION_DENIED";
        if (reason != null) {
            audit.record(sessionUser.id(), sessionUser.username(), "ACCESS_DENIED", "REJECTED",
                    reason, "PERMISSION", permission.name(), null);
            if (!"PERMISSION_DENIED".equals(reason)) sessions.clear();
            throw new AccessDeniedException("Không có quyền thực hiện thao tác " + permission + ".");
        }
        return sessionUser;
    }

    public boolean has(Permission permission) {
        return sessions.currentUser().map(user -> GRANTS.get(user.role()).contains(permission))
                .orElse(false);
    }
}

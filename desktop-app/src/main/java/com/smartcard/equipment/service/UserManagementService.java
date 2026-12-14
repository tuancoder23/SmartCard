package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.repository.UserRepository;
import com.smartcard.equipment.repository.SecurityAuditRepository;
import com.smartcard.equipment.security.AuthenticatedUser;
import com.smartcard.equipment.security.AuthorizationService;
import com.smartcard.equipment.security.Permission;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** Validation, password hashing and CRUD use cases for application users. */
public final class UserManagementService {

    private static final Set<String> ROLES = Set.of("ADMIN", "STAFF", "STUDENT");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");
    private final UserRepository repository;
    private final PasswordHasher hasher;
    private final AuthorizationService authorization;
    private final SecurityAuditRepository audit;

    public UserManagementService() {
        this(new UserRepository(), null, new SecurityAuditRepository(), new PasswordHasher());
    }

    public UserManagementService(UserRepository repository) {
        this(repository, null, new SecurityAuditRepository(), new PasswordHasher());
    }

    public UserManagementService(UserRepository repository, AuthorizationService authorization,
            SecurityAuditRepository audit, PasswordHasher hasher) {
        this.repository = repository;
        this.authorization = authorization;
        this.audit = audit;
        this.hasher = hasher;
    }

    public List<UserAccount> findAll() throws DatabaseAccessException {
        requireAdmin();
        return repository.findAll();
    }

    public UserAccount create(UserAccount account, char[] password)
            throws DatabaseAccessException {
        validate(account);
        try {
            AuthenticatedUser actor = requireAdmin();
            UserAccount created = repository.create(normalize(account), hasher.hash(password));
            if (actor != null) audit.record(actor.id(), actor.username(), "ACCOUNT_CREATED",
                    "SUCCESS", null, "USER", created.id().toString(), created.role());
            return created;
        } finally {
            clear(password);
        }
    }

    public UserAccount create(UserAccount account, char[] password, String studentCode)
            throws DatabaseAccessException {
        if (!"STUDENT".equals(account.role())) return create(account, password);
        long studentId = repository.findStudentIdByCode(
                studentCode == null ? "" : studentCode.trim());
        UserAccount linked = new UserAccount(account.id(), studentId, account.username(),
                account.displayName(), account.role(), account.status(), studentCode.trim());
        return create(linked, password);
    }

    public void update(UserAccount account, char[] optionalPassword)
            throws DatabaseAccessException {
        validate(account);
        try {
            AuthenticatedUser actor = requireAdmin();
            if ("STUDENT".equals(account.role()) && account.studentId() == null) {
                var current = repository.findCredentialById(account.id()).orElseThrow(() ->
                        new DatabaseAccessException("Người dùng không còn tồn tại."));
                if (!"STUDENT".equals(current.role())) {
                    throw new DatabaseAccessException(
                            "Không thể đổi sang STUDENT trước khi liên kết sinh viên.");
                }
            }
            String hash = optionalPassword == null || optionalPassword.length == 0
                    ? null : hasher.hash(optionalPassword);
            repository.update(normalize(account), hash);
            if (actor != null && "DISABLED".equals(account.status())) {
                audit.record(actor.id(), actor.username(), "ACCOUNT_DISABLED", "SUCCESS",
                        null, "USER", account.id().toString(), null);
            }
        } finally {
            clear(optionalPassword);
        }
    }

    public void delete(long id) throws DatabaseAccessException {
        requireAdmin();
        repository.delete(id);
    }

    public void linkStudent(long userId, String studentCode) throws DatabaseAccessException {
        AuthenticatedUser actor = requireAdmin();
        long studentId = repository.findStudentIdByCode(studentCode == null ? "" : studentCode.trim());
        repository.linkStudent(userId, studentId);
        audit.record(actor.id(), actor.username(), "STUDENT_LINK_CHANGED", "SUCCESS", null,
                "USER", Long.toString(userId), "Linked to " + studentCode.trim());
    }

    private static void validate(UserAccount account) throws DatabaseAccessException {
        if (account == null || account.username() == null
                || !account.username().trim().matches("[A-Za-z0-9][A-Za-z0-9._-]{2,63}")) {
            throw new DatabaseAccessException("Username phải có từ 3 đến 64 ký tự hợp lệ.");
        }
        if (account.displayName() == null || account.displayName().trim().isEmpty()
                || account.displayName().trim().length() > 100) {
            throw new DatabaseAccessException("Tên hiển thị phải có từ 1 đến 100 ký tự.");
        }
        if (!ROLES.contains(account.role()) || !STATUSES.contains(account.status())) {
            throw new DatabaseAccessException("Role hoặc trạng thái người dùng không hợp lệ.");
        }
        if ("STUDENT".equals(account.role()) && account.id() == null
                && account.studentId() == null) {
            throw new DatabaseAccessException("Tài khoản STUDENT mới phải liên kết sinh viên.");
        }
        if (!"STUDENT".equals(account.role()) && account.studentId() != null) {
            throw new DatabaseAccessException("Chỉ tài khoản STUDENT được liên kết sinh viên.");
        }
    }

    private static UserAccount normalize(UserAccount account) {
        return new UserAccount(
                account.id(), account.studentId(), account.username().trim(),
                account.displayName().trim(), account.role(), account.status(),
                account.studentCode());
    }

    private AuthenticatedUser requireAdmin() throws DatabaseAccessException {
        return authorization == null ? null : authorization.require(Permission.MANAGE_USERS);
    }

    private static void clear(char[] value) {
        if (value != null) {
            Arrays.fill(value, '\0');
        }
    }
}

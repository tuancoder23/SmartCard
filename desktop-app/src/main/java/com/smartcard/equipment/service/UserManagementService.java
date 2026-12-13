package com.smartcard.equipment.service;

import com.smartcard.equipment.database.DatabaseAccessException;
import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.repository.UserRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** Validation, password hashing and CRUD use cases for application users. */
public final class UserManagementService {

    private static final Set<String> ROLES = Set.of("ADMIN", "STAFF", "STUDENT");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");
    private final UserRepository repository;
    private final PasswordHasher hasher = new PasswordHasher();

    public UserManagementService() {
        this(new UserRepository());
    }

    public UserManagementService(UserRepository repository) {
        this.repository = repository;
    }

    public List<UserAccount> findAll() throws DatabaseAccessException {
        return repository.findAll();
    }

    public UserAccount create(UserAccount account, char[] password)
            throws DatabaseAccessException {
        validate(account);
        try {
            return repository.create(normalize(account), hasher.hash(password));
        } finally {
            clear(password);
        }
    }

    public void update(UserAccount account, char[] optionalPassword)
            throws DatabaseAccessException {
        validate(account);
        try {
            String hash = optionalPassword == null || optionalPassword.length == 0
                    ? null : hasher.hash(optionalPassword);
            repository.update(normalize(account), hash);
        } finally {
            clear(optionalPassword);
        }
    }

    public void delete(long id) throws DatabaseAccessException {
        repository.delete(id);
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
    }

    private static UserAccount normalize(UserAccount account) {
        return new UserAccount(
                account.id(), account.username().trim(), account.displayName().trim(),
                account.role(), account.status());
    }

    private static void clear(char[] value) {
        if (value != null) {
            Arrays.fill(value, '\0');
        }
    }
}

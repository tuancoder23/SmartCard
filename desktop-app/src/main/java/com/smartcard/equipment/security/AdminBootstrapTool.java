package com.smartcard.equipment.security;

import com.smartcard.equipment.model.UserAccount;
import com.smartcard.equipment.repository.UserRepository;
import com.smartcard.equipment.service.PasswordHasher;
import java.io.Console;
import java.util.Arrays;

/** One-time CLI entry point. It refuses to run after any ADMIN exists. */
public final class AdminBootstrapTool {
    private AdminBootstrapTool() { }

    public static void main(String[] args) throws Exception {
        Console console = System.console();
        if (console == null) {
            throw new IllegalStateException("Bootstrap cần terminal tương tác để đọc password an toàn.");
        }
        UserRepository users = new UserRepository();
        if (users.hasAdmin()) {
            throw new IllegalStateException("Database đã có ADMIN; bootstrap bị từ chối.");
        }
        String username = console.readLine("Admin username: ");
        String displayName = console.readLine("Display name: ");
        if (username == null
                || !username.trim().matches("[A-Za-z0-9][A-Za-z0-9._-]{2,63}")) {
            throw new IllegalArgumentException("Username phải có từ 3 đến 64 ký tự hợp lệ.");
        }
        if (displayName == null || displayName.trim().isEmpty()
                || displayName.trim().length() > 100) {
            throw new IllegalArgumentException("Tên hiển thị phải có từ 1 đến 100 ký tự.");
        }
        char[] password = console.readPassword("Password: ");
        char[] confirmation = console.readPassword("Confirm password: ");
        try {
            if (!Arrays.equals(password, confirmation)) {
                throw new IllegalArgumentException("Password xác nhận không khớp.");
            }
            String hash = new PasswordHasher().hash(password);
            users.bootstrapAdmin(
                    new UserAccount(null, username.trim(), displayName.trim(), "ADMIN", "ACTIVE"), hash);
            console.printf("Đã tạo ADMIN %s.%n", username);
        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(confirmation, '\0');
        }
    }
}

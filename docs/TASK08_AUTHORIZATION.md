# Task 08 — Authentication và RBAC

## Luồng chính

```text
Login Screen
    │ username/password
    ▼
AuthenticationService ── verify Argon2id/PBKDF2 ── MySQL users
    │                         │
    │                         └─ PBKDF2 đúng → rehash Argon2id
    ▼
SessionManager (memory only)
    │
    ▼
Role Dashboard → secured Service → AuthorizationService → recheck users/status/role
                                        │
                                        └─ security_audit
```

Mượn thiết bị không tin trạng thái boolean từ Controller:

```text
Session + target student + connected card
  → RSA challenge-response
  → VERIFY_PIN
  → card/student ACTIVE và đúng chủ sở hữu
  → BorrowAuthorization(user, student, card, session, expires≤60s)
  → consume một lần
  → transaction tạo loans/loan_items và đổi equipment status
```

Logout, ngắt thẻ, transport failure hoặc thay session đều hủy bằng chứng chưa dùng.
ADMIN/STAFF được trả thiết bị không cần thẻ; STUDENT không có quyền trả.

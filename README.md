# Smart Card Equipment Management

Nền tảng quản lý thiết bị sử dụng thẻ thông minh, gồm Java Card applet, ứng dụng desktop JavaFX và cơ sở dữ liệu MySQL.

## Công nghệ dự kiến

- Java Card Classic với JCKit 7.3.0.0
- Java 17, JavaFX 21 và Maven
- MySQL 8 và JDBC
- `javax.smartcardio` để giao tiếp APDU

## Cấu trúc repository

```text
smartcard-applet/  Project JCIDE và Java Card Applet chính
desktop-app/       Ứng dụng desktop/PCSC đang phát triển
database/          Flyway migration cho schema quản lý MySQL
docs/              Tài liệu kiến trúc, giao thức và dữ liệu
```

## Trạng thái hiện tại

TASK 05 JavaFX Desktop MVP đã được chủ dự án xác nhận kiểm thử hoàn tất. TASK 06 triển khai RSA-2048 challenge-response. Task 07 bổ sung Flyway, CRUD và phiếu mượn nhiều thiết bị có transaction/rollback. Task 08 bổ sung Login, Argon2id/PBKDF2 migration, session in-memory, RBAC ADMIN/STAFF/STUDENT, Dashboard theo role, liên kết tài khoản sinh viên, security audit và bằng chứng RSA + PIN dùng một lần cho nghiệp vụ mượn.

Các quyết định cần được nhóm thống nhất trước khi triển khai:

- Chiến lược versioning cho các lệnh APDU tương lai.
- Cơ chế xác thực issuer/admin thay cho personalization demo và secure messaging production.
- Chính sách retention/backup cho lịch sử mượn và audit.
- Cấu trúc Maven một repository nhiều module hay các build độc lập.

## Tài liệu

- [Kiến trúc tổng thể](docs/ARCHITECTURE.md)
- [Giao thức APDU](docs/APDU_PROTOCOL.md)
- [Định dạng hồ sơ trên thẻ](docs/CARD_PROFILE_FORMAT.md)
- [Thiết kế cơ sở dữ liệu](docs/DATABASE_DESIGN.md)
- [RSA Authentication TASK 06](docs/RSA_AUTHENTICATION.md)
- [Migration database](database/README.md)
- [Kiểm thử TASK 07](desktop-app/TEST_TASK07_DATABASE.md)
- [Authentication/RBAC TASK 08](docs/TASK08_AUTHORIZATION.md)
- [Kiểm thử TASK 08](desktop-app/TEST_TASK08_SECURITY.md)
- [Quy tắc cộng tác](AGENTS.md)
- [Build và test applet](smartcard-applet/README.md)
- [PC/SC smoke test](desktop-app/README.md)

## Nguyên tắc cấu hình an toàn

Không commit PIN, mật khẩu database, khóa AES hoặc vật liệu mật mã. Khi bắt đầu triển khai, các giá trị nhạy cảm phải được cung cấp từ biến môi trường, secret store hoặc cơ chế quản lý khóa được nhóm phê duyệt. Chỉ commit file cấu hình mẫu chứa tên biến và giá trị giả không nhạy cảm.

## Kiểm tra cấu trúc

Từ thư mục gốc repository, chạy PowerShell:

```powershell
Get-ChildItem -Recurse -Force | Select-Object FullName
git status --short
```


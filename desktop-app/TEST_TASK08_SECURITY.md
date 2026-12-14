# Task 08 — Authentication, RBAC và role-based Dashboard

## Automated test

```powershell
Set-Location desktop-app
mvn test
```

Integration test chỉ được chạy trên schema có tên `smartcard_test`:

```powershell
$env:SMARTCARD_TEST_DB_URL = "jdbc:mysql://localhost:3306/smartcard_test"
$env:SMARTCARD_TEST_DB_USER = "<test-user>"
$env:SMARTCARD_TEST_DB_PASSWORD = "<test-password>"
mvn -Pmysql-it verify
```

Test clean/migrate database test, không chạy `clean` trên database chính.

## Checklist JavaFX/MySQL

1. Migrate database chính đến version 6 và bootstrap ADMIN bằng CLI.
2. Xác nhận app mở Login, sai password và account DISABLED đều bị từ chối.
3. Tạo STAFF và STUDENT đã liên kết; xác nhận mở đúng dashboard theo role.
4. Tạo một STUDENT chưa liên kết trực tiếp trong dữ liệu test; xác nhận password
   đúng nhưng không tạo session và UI yêu cầu ADMIN liên kết.
5. Xác nhận STAFF không thấy quản trị user; STUDENT chỉ thấy hồ sơ/lịch sử mình.
6. ADMIN liên kết STUDENT cũ; thử liên kết lại hoặc trùng sinh viên và xác nhận bị từ chối.
7. Kết nối thẻ đúng sinh viên, cấp quyền RSA + PIN rồi tạo phiếu trong 60 giây.
8. Thử dùng lại bằng chứng, đợi quá 60 giây, logout hoặc ngắt thẻ; tất cả phải bị từ chối.
9. Thu hồi RSA key, block card hoặc disable account rồi thử mượn; phải bị từ chối.
10. Xác nhận `security_audit` có login/logout/access denied/account/link events và
    `card_auth_audit` tiếp tục nhận kết quả RSA, không chứa password/PIN.
11. ADMIN/STAFF trả từng món; kiểm tra trạng thái phiếu/thiết bị và rollback Task 07.

JavaFX end-to-end và APDU cần môi trường có màn hình cùng Smart Card/JAVACOS thật;
unit test không thay thế bước nghiệm thu này.

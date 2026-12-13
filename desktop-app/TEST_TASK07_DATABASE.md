# Task 07 — Database integration checklist

## 1. Unit test

```powershell
Set-Location desktop-app
mvn test
```

## 2. Flyway trên database thật

Sao lưu schema, cấu hình `SMARTCARD_MIGRATION_DB_*`, sau đó:

```powershell
mvn flyway:migrate
mvn flyway:info
```

Xác nhận version 4 là `Success` và có chín bảng: tám bảng nghiệp vụ cộng
`flyway_schema_history`.

## 3. Integration test MySQL riêng

Tạo schema `smartcard_test` và test account chỉ có quyền trên schema này. Test sẽ
từ chối chạy nếu URL không kết thúc bằng `/smartcard_test`.

```powershell
$env:SMARTCARD_TEST_DB_URL = "jdbc:mysql://localhost:3306/smartcard_test"
$env:SMARTCARD_TEST_DB_USER = "<test-user>"
$env:SMARTCARD_TEST_DB_PASSWORD = "<test-password>"
mvn -Pmysql-it verify
```

Test sẽ clean/migrate database test, kiểm tra CRUD, foreign key, phiếu hai thiết
bị, trả từng món và rollback khi một mã thiết bị không tồn tại.

## 4. Kiểm thử JavaFX thủ công

1. Mở tab **Quản lý MySQL**, xác nhận dữ liệu tải thành công.
2. Tạo một user `ADMIN` hoặc `STAFF` với mật khẩu tối thiểu 8 ký tự.
3. Tạo ít nhất ba thiết bị ở trạng thái `AVAILABLE`.
4. Ghi Profile lên Smart Card để sinh viên và card được liên kết trong MySQL.
5. Tạo một phiếu chứa hai mã thiết bị, xác nhận cả hai chuyển `BORROWED`.
6. Trả thiết bị thứ nhất, xác nhận phiếu `PARTIALLY_RETURNED`.
7. Trả thiết bị thứ hai, xác nhận phiếu `RETURNED` và cả hai thiết bị `AVAILABLE`.
8. Thử mượn một mã hợp lệ cùng một mã không tồn tại; xác nhận không có phiếu mới
   và thiết bị hợp lệ vẫn `AVAILABLE`.
9. Thử xóa sinh viên/thiết bị/user đã có lịch sử; xác nhận foreign key từ chối và
   UI hướng dẫn chuyển trạng thái thay vì mất lịch sử.
10. Xác minh RSA lại sau migration; audit mới phải tiếp tục ghi thành công.

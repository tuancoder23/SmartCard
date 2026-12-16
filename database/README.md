# Database migration

## Database hiện có từ Task 06

Sao lưu schema trước lần migration đầu tiên. Từ `desktop-app`, khai báo credential
của tài khoản migration rồi chạy Flyway:

```powershell
$env:SMARTCARD_MIGRATION_DB_URL = "jdbc:mysql://localhost:3306/smartcard"
$env:SMARTCARD_MIGRATION_DB_USER = "<migration-user>"
$env:SMARTCARD_MIGRATION_DB_PASSWORD = "<migration-password>"

mvn flyway:migrate
```

Flyway tự baseline database Task 06 ở version 2 rồi chạy V003–V006. V004 bảo toàn
RSA key/audit, đổi `card_rsa_keys` thành `trusted_card_keys`, chuyển registry sang
`students`/`cards`, sau đó xóa bảng registry cũ. V005 thêm liên kết nullable
`users.student_id`; V006 tạo `security_audit` cho Task 08; V007 bổ sung vòng đời
Smart Card và chính sách `must_change_pin` của Task 09.

## Database sạch

Tạo schema rỗng `smartcard`, cấp quyền cho migration account rồi chạy cùng lệnh.
Flyway sẽ chạy V001 đến V007 và tạo `flyway_schema_history`.

Không dùng `flyway:clean` với database thật. Maven đã đặt `cleanDisabled=true`.

## Quyền gợi ý

Giá trị password bên dưới chỉ là placeholder, không đưa credential thật vào Git:

```sql
CREATE USER IF NOT EXISTS 'smartcard_runtime'@'localhost'
    IDENTIFIED BY '<runtime-password>';
GRANT SELECT, INSERT, UPDATE, DELETE ON smartcard.*
    TO 'smartcard_runtime'@'localhost';

CREATE USER IF NOT EXISTS 'smartcard_migration'@'localhost'
    IDENTIFIED BY '<migration-password>';
GRANT ALL PRIVILEGES ON smartcard.*
    TO 'smartcard_migration'@'localhost';
```

Sau migration, ứng dụng vẫn dùng `SMARTCARD_DB_URL`, `SMARTCARD_DB_USER` và
`SMARTCARD_DB_PASSWORD` của runtime account.

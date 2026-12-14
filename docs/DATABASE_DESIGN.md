# Thiết kế cơ sở dữ liệu

## Phạm vi Task 07–08

MySQL 8 lưu dữ liệu quản lý tập trung. Java Card vẫn bảo vệ PIN, khóa bí mật và
thực hiện mật mã. Database không lưu PIN, private key, khóa AES, challenge, chữ ký
RSA hay APDU payload nhạy cảm.

Schema được quản lý bằng Flyway. `V001` và `V002` là nền Task 05/06; Task 07 thêm:

- `V003__create_task07_management_schema.sql`;
- `V004__migrate_task06_registry_and_trust_store.sql`.
- `V005__link_users_to_students.sql`;
- `V006__create_security_audit.sql`.

Không sửa migration đã được áp dụng. Database Task 06 đã tồn tại được baseline ở
version 2, sau đó chạy V003 đến V006. Database sạch chạy đầy đủ V001 đến V006.

## Bảng sau Task 08

| Bảng | Trách nhiệm |
|---|---|
| `students` | Hồ sơ quản lý sinh viên và trạng thái hoạt động |
| `cards` | Card UID 8 byte, chủ sở hữu và vòng đời thẻ |
| `trusted_card_keys` | RSA public key/fingerprint ACTIVE hoặc REVOKED |
| `card_auth_audit` | Audit append-only của xác minh RSA |
| `equipment` | Một dòng cho một thiết bị vật lý có mã duy nhất |
| `users` | Tài khoản ADMIN/STAFF/STUDENT; Argon2id hoặc PBKDF2 legacy |
| `security_audit` | Login/logout, access denied và quản trị tài khoản/liên kết |
| `loans` | Header của một phiếu mượn nhiều thiết bị |
| `loan_items` | Các thiết bị và trạng thái trả riêng trong phiếu |
| `flyway_schema_history` | Lịch sử migration do Flyway quản lý |

`student_card_registry` được chuyển dữ liệu sang `students`/`cards` rồi xóa.
`card_rsa_keys` được đổi tên thành `trusted_card_keys`; ID và audit Task 06 được giữ.

## Quan hệ và invariant

```text
students 1 ─── 0..1 cards 1 ─── 0..1 trusted_card_keys
    │                  │                    │
    │                  │                    └──< card_auth_audit
    │                  └──< loans
    └──< loans >── users
            │
            └──< loan_items >── equipment
```

Task 08 thêm quan hệ `students 1 ─── 0..1 users` qua `users.student_id`. Cột này
nullable để giữ tài khoản STUDENT cũ; ứng dụng không cấp session nghiệp vụ cho
STUDENT chưa liên kết. STUDENT mới bắt buộc có liên kết và unique constraint ngăn
một sinh viên thuộc nhiều tài khoản.

- Mã sinh viên là `SV` + 5..12 chữ số và unique.
- Card UID đúng 8 byte, unique; một sinh viên có tối đa một card đang liên kết.
- Mã thiết bị và username unique.
- Một thiết bị chỉ được mượn khi đang `AVAILABLE`.
- Một phiếu có một hoặc nhiều `loan_items`.
- Trả từng món chuyển phiếu sang `PARTIALLY_RETURNED`; trả hết chuyển sang `RETURNED`.
- Xóa entity đã có quan hệ lịch sử bị foreign key từ chối; dùng trạng thái
  `INACTIVE`, `DISABLED` hoặc `RETIRED` thay cho xóa.

## Transaction

Tạo phiếu chạy trong một transaction `SERIALIZABLE`:

1. Khóa sinh viên, card ACTIVE và người xử lý.
2. Chuẩn hóa, sắp xếp rồi khóa toàn bộ thiết bị bằng `SELECT ... FOR UPDATE`.
3. Nếu tất cả `AVAILABLE`, tạo `loans`, `loan_items` và chuyển thiết bị sang
   `BORROWED`.
4. Nếu bất kỳ bước nào lỗi, rollback toàn bộ; không tạo phiếu một phần.

Trả thiết bị cũng khóa `loan_items` và `equipment`, cập nhật hai bảng trong cùng
transaction rồi tính lại trạng thái header.

Ghi Profile lên card giữ quy tắc Task 05: desktop mở transaction sinh viên/card,
ghi Applet trước, sau đó commit MySQL. Nếu APDU lỗi thì rollback MySQL. Nếu card đã
ghi nhưng commit database lỗi, UI yêu cầu đối soát vì không có distributed
transaction giữa Java Card và MySQL.

## Tài khoản và bí mật

- Migration account: DDL, chỉ dùng khi chạy Flyway.
- Runtime account: `SELECT`, `INSERT`, `UPDATE`, `DELETE` trên schema nghiệp vụ;
  không có `CREATE`, `ALTER`, `DROP`.
- Test account: toàn quyền chỉ trên schema `smartcard_test`.
- Credential chỉ đến từ biến môi trường, không nằm trong source/migration.
- Mật khẩu mới dùng Argon2id với salt ngẫu nhiên. PBKDF2-HMAC-SHA256 cũ chỉ được
  đọc trong projection xác thực nội bộ, tự nâng cấp sang Argon2id sau khi verify
  thành công và không bao giờ đưa lên UI/log.

## Thời gian và audit

MySQL lưu timestamp với precision microsecond. Ứng dụng hiển thị theo timezone máy
desktop. `card_auth_audit` giữ kết quả `SUCCESS`/`REJECTED`, fingerprint, reader,
failure code và correlation ID; không lưu dữ liệu mật mã nhạy cảm.
`security_audit` tách khỏi audit RSA và không lưu password, PIN hoặc key material.

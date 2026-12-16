# Task 09 — Student & Smart Card lifecycle

Phạm vi là đồ án/JAVACOS. Applet giữ nguyên APDU contract và personalization demo;
đây không phải quy trình phát hành production.

## Phát hành

```mermaid
flowchart TD
    A[Admin chọn sinh viên và kết nối thẻ] --> B[Đọc Card ID + RSA public key]
    B --> C[Xác minh RSA challenge-response]
    C --> D[Xác nhận PIN hiện tại đúng PIN demo 123456]
    D --> E[MySQL: card/key PENDING, must_change_pin=true]
    E --> F[Ghi Profile v1 bằng AES trên Applet]
    F --> G{Applet xác nhận profile?}
    G -- Không --> H[MySQL: FAILED; không tin cậy key]
    G -- Có --> I[MySQL transaction: card/key ACTIVE]
    I --> J[Audit CARD_ISSUED]
    F -. MySQL lỗi sau ghi .-> K[Giữ PENDING để Admin đối soát]
```

Không suy đoán PIN mặc định: workflow gửi `VERIFY_PIN 123456` trước khi tạo bản ghi
PENDING. Nếu Applet không xác nhận, phát hành dừng. PIN và APDU data không được log.

## Đổi PIN lần đầu

Student đăng nhập, kết nối đúng thẻ ACTIVE của mình. Khi `must_change_pin=true`, UI
chuyển sang tab PIN và tầng service/repository từ chối xác thực mượn. Student nhập PIN
cũ, PIN mới và xác nhận. Chỉ sau `CHANGE_PIN -> 9000` mới cập nhật cờ thành false.

Nếu APDU thành công nhưng MySQL lỗi, cờ vẫn true. Student dùng **Đối soát PIN đã đổi**,
nhập PIN hiện tại; Desktop gọi `VERIFY_PIN`, rồi mới hoàn tất cờ. Không reset PIN.

## Khóa, thu hồi và thay thế

```mermaid
flowchart LR
    A[ACTIVE] -->|Khóa| B[BLOCKED]
    A -->|Thu hồi| C[REVOKED]
    B -->|Thu hồi| C
    A -->|Thay thế thành công| C
    B -->|Thay thế thành công| C
    D[Thẻ mới PENDING] -->|Hoàn tất| E[Thẻ mới ACTIVE]
    D -->|Ghi thẻ thất bại| F[FAILED]
```

Thu hồi đồng thời chuyển RSA key sang REVOKED. Thay thế tạo row mới và giữ nguyên row,
audit, phiếu mượn của thẻ cũ. Mỗi sinh viên chỉ có tối đa một thẻ ACTIVE/BLOCKED.

## Thao tác JavaFX

1. Admin mở tab **Sinh viên**, chọn sinh viên.
2. Kết nối JAVACOS/PCSC, sau đó mở **Quản lý → Smart Card**.
3. Chọn **Phát hành thẻ mới**. Dùng **Đối soát PENDING** nếu thẻ đã ghi nhưng bước
   hoàn tất MySQL bị lỗi.
4. Chọn row thẻ để khóa/thu hồi. Khi thay thế, chọn sinh viên và row thẻ cũ rồi kết nối
   thẻ mới trước khi bấm **Thay thế thẻ đã chọn**.
5. Student chỉ thấy lịch sử thẻ của mình. Khi có cờ bắt buộc, kết nối thẻ và đổi PIN tại
   tab **PIN** trước khi cấp quyền mượn.

## Kiểm thử

- `mvn test`: unit/resource tests.
- `Task09CardLifecycleIT`: migration và lifecycle MySQL; chỉ chạy với schema
  `smartcard_test` và `SMARTCARD_TEST_DB_*`.
- E2E JAVACOS cần simulator có card present và database test đã migrate V007.

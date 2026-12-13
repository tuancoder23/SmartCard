# TASK 06 — Desktop RSA Authentication Checklist

## Tự động

```powershell
Set-Location desktop-app
mvn test
```

Bộ test phải bao phủ APDU `60/61/62`, RSA-2048 SPKI fingerprint, challenge-response thành công, key chưa enroll, signature bị sửa và binding domain/version/challenge. Key pair test được sinh runtime; repository không chứa private-key fixture.

Kết quả source hiện tại: `PASS` — 24 test, 0 failure, 0 error.

Kiểm tra PC/SC ngày 13/12/2026 thấy `JAVACOS Virtual Contact Reader 0` và `JAVACOS Virtual Contactless Reader 1`, nhưng cả hai `card present: false`; runtime RSA chưa thể chạy trong phiên này.

## MySQL

1. Chạy `V001`, sau đó `V002` trên MySQL 8 sạch.
2. Xác nhận hai bảng `card_rsa_keys`, `card_auth_audit` và constraint/index được tạo.
3. Enroll một instance mới; xác nhận đúng một key `ACTIVE`.
4. Enroll lặp đúng thẻ; không tạo row thứ hai.
5. Revoke fingerprint; xác nhận `REVOKED` và có `revoked_at`.
6. Không lưu challenge, signature, PIN hoặc private material.

Môi trường kiểm tra source ngày 13/12/2026 chưa có MySQL CLI và chưa cấu hình `SMARTCARD_DB_*`, vì vậy migration/integration MySQL là `NOT RUN`.

## JAVACOS + GUI

| ID | Kịch bản | Kết quả mong đợi | Trạng thái |
|---|---|---|---|
| R-D01 | Install Applet mới | RSA-2048 keygen và install thành công | NOT RUN |
| R-D02 | GET_CARD_ID qua reset | Card ID 8 byte giữ nguyên | NOT RUN |
| R-D03 | GET_RSA_KEY_INFO | `01 01 01 08 00 03` | NOT RUN |
| R-D04 | Đọc modulus/exponent | 256 byte, exponent `010001` | NOT RUN |
| R-D05 | Verify trước enroll | `KEY_NOT_ENROLLED`, audit rejected | NOT RUN |
| R-D06 | Admin enroll | MySQL có key ACTIVE | NOT RUN |
| R-D07 | Nút Xác minh RSA | UI báo Đã xác minh và hiện fingerprint | NOT RUN |
| R-D08 | Replay signature cũ | Challenge mới làm verify thất bại | NOT RUN |
| R-D09 | Revoke rồi verify | `KEY_REVOKED`, audit rejected | NOT RUN |
| R-D10 | Disconnect/rút thẻ | UI xóa trạng thái authenticated | NOT RUN |
| R-D11 | Regression PIN/Profile/Photo | Task 03–05 vẫn hoạt động | NOT RUN |

Không chuyển runtime case thành PASS chỉ từ code review hoặc unit test.

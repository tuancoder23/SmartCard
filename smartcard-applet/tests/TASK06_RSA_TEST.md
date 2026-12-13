# TASK 06 — RSA Authentication Test

## Trạng thái build

- Desktop Maven/JUnit: **PASS ngày 13/12/2026 — 24 test, 0 failure, 0 error**.
- Applet source compile với Java Card API 3.0.4, source/target 1.7: **PASS ngày 13/12/2026**; chỉ có cảnh báo bootstrap classpath của JDK 8.
- Converter/verifier `ft222`: **PASS ngày 13/12/2026 — 0 error, 0 warning**; CAP tạo trong thư mục tạm có kích thước 33.331 byte.
- JAVACOS runtime: **BLOCKED/NOT RUN**; PC/SC thấy hai virtual reader nhưng cả hai báo `card present: false`. Không suy ra runtime PASS từ compile/converter.

## Luồng dương

1. Cài instance mới và SELECT Applet.
2. `80 10 00 00 08`: nhận Card ID 8 byte; reset/SELECT lại vẫn nhận cùng giá trị.
3. `80 60 00 00 06`: nhận `01 01 01 08 00 03 90 00`.
4. `80 61 00 00 00`: nhận modulus 256 byte và `90 00`.
5. `80 61 01 00 03`: nhận `01 00 01 90 00`.
6. Admin enroll key vào MySQL; fingerprint phải là SHA-256 SPKI DER.
7. Gửi challenge ngẫu nhiên 32 byte qua INS `62`; nhận signature 256 byte.
8. Desktop verify thành công và audit `SUCCESS`.

## Luồng âm và biên

| ID | Kịch bản | Kết quả |
|---|---|---|
| R06-01 | Challenge 31 hoặc 33 byte | `6700` |
| R06-02 | Le signature khác 256 | `6700` |
| R06-03 | P1/P2 sai | `6A86` |
| R06-04 | Public component selector sai | `6A86` |
| R06-05 | Key chưa enroll | Desktop từ chối `KEY_NOT_ENROLLED`, audit `REJECTED` |
| R06-06 | Key đã revoke | Desktop từ chối `KEY_REVOKED`, audit `REJECTED` |
| R06-07 | Đổi một bit challenge | Chữ ký cũ verify thất bại |
| R06-08 | Đổi một bit signature | `SIGNATURE_INVALID` |
| R06-09 | Modulus/Card ID khác DB | `KEY_MATERIAL_MISMATCH` |
| R06-10 | Replay signature với challenge mới | Verify thất bại |
| R06-11 | Deselect trong phiên | Buffer ký transient bị xóa; key persistent còn nguyên |
| R06-12 | Xóa/cài lại instance | Card ID, RSA key và fingerprint mới |

## Regression

Chạy lại GET_CARD_ID, PIN, Profile v1, Photo v1 và toàn bộ `mvn test`. Không ghi PIN, challenge, signature, private key hoặc APDU raw vào log.

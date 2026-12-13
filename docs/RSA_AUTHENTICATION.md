# RSA Authentication — TASK 06

## 1. Mục tiêu và phạm vi

TASK 06 xác thực thẻ với Desktop bằng RSA challenge-response. Cơ chế này không xác thực Desktop với thẻ, không thay PIN và không tạo secure messaging cho các APDU tiếp theo.

## 2. Quyết định đã phê duyệt

- RSA-2048, private key dạng CRT.
- SHA-256 with RSA PKCS#1 v1.5.
- Exponent bắt buộc 65537 (`01 00 01`).
- Key pair sinh một lần khi cài Applet và lưu persistent.
- Challenge 32 byte do `SecureRandom` trên Desktop sinh mới mỗi lần.
- Chữ ký dài 256 byte; short APDU với `Le=00`.
- Chỉ xuất public modulus/exponent.
- Fingerprint là SHA-256 của X.509 SubjectPublicKeyInfo DER.
- MySQL quản lý enrollment, trạng thái `ACTIVE`/`REVOKED` và audit.

## 3. Trust model

Desktop không tin public key chỉ vì key được đọc từ thẻ. Public key phải được đăng ký trước bằng công cụ phát hành có database credential riêng. Xác thực thường chỉ đọc trust store; không tự động enroll.

Fingerprint là định danh bảo mật của key. Card ID 8 byte là định danh instance Applet, được sinh ngẫu nhiên khi install và được ràng buộc cùng public key trong MySQL.

## 4. Luồng phát hành

1. Cài instance Applet mới; Applet sinh Card ID và RSA key pair.
2. Admin chạy `CardKeyAdminTool enroll <reader>` bằng database account phát hành.
3. Tool SELECT Applet, đọc Card ID, key info, modulus và exponent.
4. Desktop kiểm tra RSA-2048/exponent 65537, dựng SPKI DER và tính fingerprint.
5. MySQL khóa theo Card ID/fingerprint và thêm bản ghi `ACTIVE`; enrollment lặp đúng material là idempotent.
6. Không kích hoạt lại key `REVOKED` tự động.

## 5. Luồng xác thực

1. Đọc Card ID và public material.
2. Tính fingerprint cục bộ.
3. Tìm đúng bản ghi MySQL; yêu cầu `ACTIVE` và so khớp Card ID/modulus/exponent/fingerprint.
4. Sinh challenge 32 byte mới.
5. Gửi `AUTHENTICATE_CHALLENGE` và nhận signature 256 byte.
6. Verify `SHA256withRSA` trên `SC-AUTH1 || 01 || challenge`.
7. Ghi audit `SUCCESS` hoặc `REJECTED`; không ghi challenge/signature/APDU raw.

## 6. Thu hồi

`CardKeyAdminTool revoke <fingerprint>` chuyển key `ACTIVE` thành `REVOKED` và đặt `revoked_at`. Applet không được thay đổi; lần xác thực sau bị Desktop từ chối trước khi challenge-response được coi là trusted.

## 7. Giới hạn

- Cài lại Applet tạo Card ID và key pair mới; bản ghi cũ cần được thu hồi theo quy trình vận hành.
- Task 08 sẽ thay công cụ phát hành bằng Admin/RBAC hoàn chỉnh. Task 06 không tạo màn hình Admin không có xác thực.
- Không coi RSA challenge-response là secure messaging hoặc authorization cho ghi profile.

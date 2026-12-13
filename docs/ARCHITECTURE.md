# Kiến trúc Smart Card Equipment Management

## 1. Mục tiêu

Hệ thống hỗ trợ quản lý thiết bị bằng danh tính và dữ liệu bảo mật trên smart card. Tài liệu này định nghĩa ranh giới thành phần ban đầu; chưa phải thiết kế triển khai chi tiết.

## 2. Thành phần

### Smart Card Applet

- Nằm trong `smartcard-applet/`.
- Chạy trên Java Card Classic, build bằng toolchain tương thích JCKit 7.3.0.0.
- Nhận và trả APDU theo contract trong `APDU_PROTOCOL.md`.
- Chịu trách nhiệm bảo vệ trạng thái trên thẻ, kiểm soát truy cập và tính nguyên tử khi cập nhật dữ liệu.
- Không phụ thuộc Java SE, JavaFX, JDBC hoặc MySQL.

Source trong package `equipmentcard` được chia theo trách nhiệm:

| Class | Trách nhiệm |
|---|---|
| `equipmentcard` | Install/register, lifecycle, dispatch và điều phối command handler |
| `ApduConstants` | CLA, INS, status word và độ dài response thuộc contract hiện có |
| `ApduUtils` | Kiểm tra P1/P2, Lc/Le và nhận đủ short-APDU command data |
| `PinManager` | `OwnerPIN`, retry counter, verify/change PIN và validation lifecycle |
| `ProfileCodec` | Kiểm tra Profile v1, UTF-8, mã sinh viên và ngày sinh |
| `ProfileStorage` | Encrypted record persistent và transaction đánh dấu valid/invalid |
| `CryptoManager` | AES-CBC, PKCS#7, CBC-MAC, IV/key generation và transient workspace |
| `PhotoStorage` | Vùng Photo v1 persistent 12 KiB và trạng thái ghi tuần tự/commit |
| `PhotoCryptoManager` | Mã hóa chunk AES-CBC, MAC fixed-capacity và đọc ảnh theo block |
| `JpegValidator` | Kiểm tra marker JPEG baseline và kích thước SOF0 theo luồng ghi |
| `RsaAuthenticationManager` | Card ID persistent, RSA CRT-2048 persistent, xuất public component và ký challenge |

`equipmentcard` vẫn là Applet duy nhất. Các helper không cấp phát object trong
`process()`; các object manager được tạo một lần khi install.

### Desktop Application

- Nằm trong `desktop-app/`.
- Chạy trên Java 17 với JavaFX 21; Maven sẽ quản lý build và dependency khi module được khởi tạo.
- Giao tiếp với card reader qua `javax.smartcardio`.
- Chuyển use case thành APDU, diễn giải phản hồi và hiển thị trạng thái cho người dùng.
- Truy cập MySQL 8 qua JDBC thông qua lớp repository/data-access; controller JavaFX không truy vấn database trực tiếp.

TASK 05 bổ sung JavaFX Desktop MVP theo luồng:

```text
FXML/CSS -> DashboardController -> CardService -> javax.smartcardio -> Applet
                         |
                         +-> StudentProfileService -> Profile v1 bytes
                         +-> StudentPhotoService   -> Photo v1 JPEG/chunks
                         +-> RsaCardAuthenticationService -> MySQL trust -> RSA verify
```

- `DashboardController` chỉ điều phối form/trạng thái UI; mọi PC/SC I/O chạy trên
  một executor nền và kết quả được đưa về JavaFX Application Thread.
- `CardService` sở hữu một connection/channel, SELECT Applet trước khi công bố
  trạng thái connected và giải phóng connection khi lỗi/shutdown.
- `ApduCommands` là nơi duy nhất đóng gói APDU theo contract hồ sơ và Photo v1.
- `ApduResponse` ánh xạ status word sang thông báo; không log command data.
- `StudentProfileService` encode/decode Profile v1; không triển khai lại AES/MAC.
- `StudentPhotoService` crop/resize/nén JPEG 128 × 192 và kiểm tra metadata ảnh;
  AES/MAC vẫn chỉ chạy trên applet.
- `PcscSmokeTest` được giữ làm công cụ chẩn đoán terminal/SELECT độc lập với GUI.

TASK 05 chưa có repository/database layer vì MySQL nằm ngoài phạm vi MVP.

### Database

- Artifact database nằm trong `database/`.
- MySQL 8 lưu dữ liệu quản lý thiết bị, ánh xạ thẻ và lịch sử nghiệp vụ/audit theo schema đã được phê duyệt.
- Không lưu PIN thuần, khóa AES thuần hoặc bí mật xác thực của thẻ.
- DDL được version hóa bằng Flyway; migration đã áp dụng không được sửa checksum.
- Migration chạy bằng credential DDL riêng, runtime JavaFX chỉ có quyền DML.

`database/` chứa lịch sử migration từ registry Task 05, RSA trust store Task 06 đến
schema quản lý nghiệp vụ Task 07. `DATABASE_DESIGN.md` là contract schema đã triển khai.

TASK 06 bổ sung `card_rsa_keys` và `card_auth_audit`. Fingerprint public key là trust identifier; Desktop chỉ chấp nhận challenge-response sau khi toàn bộ key material khớp bản ghi `ACTIVE`. Công cụ phát hành/thu hồi dùng database credential riêng cho đến khi TASK 08 cung cấp Admin/RBAC.

TASK 07 chuẩn hóa registry thành `students`/`cards`, đổi trust store thành
`trusted_card_keys` và thêm quản lý `equipment`, `users`, `loans`, `loan_items`.
Controller JavaFX chỉ gọi application service; repository sở hữu JDBC và service
đặt ranh giới transaction. Một phiếu chứa nhiều thiết bị, được tạo nguyên tử và
có thể trả từng món. Flyway chạy bằng migration credential riêng; JavaFX runtime
không có quyền DDL.

## 3. Luồng phụ thuộc

```text
Người dùng
    |
    v
JavaFX UI -> Application Service -> Card Gateway -> javax.smartcardio -> Card Reader -> Applet
                     |
                     +------------> Repository -> JDBC -> MySQL 8
```

UI không gửi APDU và không thực thi SQL trực tiếp. Application service điều phối use case; card gateway và repository là hai biên hạ tầng độc lập.

## 4. Ranh giới dữ liệu và tin cậy

- Card là môi trường tài nguyên hạn chế; chỉ dữ liệu tối thiểu cần bảo vệ hoặc cần dùng offline mới nên đặt trên thẻ.
- Desktop là môi trường không đáng tin cậy đối với secret dài hạn; không nhúng PIN, credential hay khóa vào binary/cấu hình được commit.
- Database là nguồn dữ liệu quản lý tập trung nhưng không thay thế cơ chế xác thực trên thẻ.
- Dữ liệu nhận từ thẻ, UI và database đều phải được kiểm tra độ dài, kiểu, miền giá trị và trạng thái trước khi sử dụng.

## 5. Nguyên tắc bảo mật

- Thiết kế theo least privilege và deny-by-default.
- Không ghi log APDU nhạy cảm, PIN, khóa hoặc credential.
- Không hardcode secret; secret runtime đến từ kênh cấu hình được nhóm phê duyệt.
- Mọi lựa chọn thuật toán, kích thước khóa, secure messaging và vòng đời khóa là quyết định kiến trúc riêng, cần threat model và review.
- Mã hóa đường truyền tới MySQL và quyền database tối thiểu sẽ được cấu hình ở giai đoạn triển khai.

## 6. Khả năng tương thích và version

Ba thành phần applet, desktop và schema database phải có version tương thích được kiểm tra rõ ràng. Chưa xác định cơ chế negotiation/version encoding; không thêm trường APDU cho đến khi contract được chốt.

JCKit phải được cung cấp từ môi trường build hợp lệ; không commit SDK hoặc artifact có ràng buộc giấy phép vào repository nếu chưa được phép.

Refactor tách Applet thành nhiều class làm thay đổi class/object layout của CAP.
Contract APDU và định dạng record mã hóa không đổi, nhưng chưa có bằng chứng rằng
CAP mới có thể upgrade tại chỗ trên instance đã cài. Với JCIDE/JAVACOS phải xóa
instance cũ, nạp CAP mới và cài lại; profile/key của instance cũ không được migrate.

## 7. Quyết định còn mở

- Cấu trúc Maven và plugin/toolchain dùng để build applet.
- Các mã/encoding APDU cho use case ngoài Profile v1 và Photo v1.
- Cơ chế issuer/admin và secure messaging thay cho personalization demo.
- Chính sách upgrade/migration instance Applet và giới hạn CAP/EEPROM mục tiêu.
- Bộ bảng, khóa, index và retention policy của database.
- Packaging, logging, audit và chiến lược triển khai desktop.


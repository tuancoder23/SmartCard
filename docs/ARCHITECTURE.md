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

### Desktop Application

- Nằm trong `desktop-app/`.
- Chạy trên Java 17 với JavaFX 21; Maven sẽ quản lý build và dependency khi module được khởi tạo.
- Giao tiếp với card reader qua `javax.smartcardio`.
- Chuyển use case thành APDU, diễn giải phản hồi và hiển thị trạng thái cho người dùng.
- Truy cập MySQL 8 qua JDBC thông qua lớp repository/data-access; controller JavaFX không truy vấn database trực tiếp.

### Database

- Artifact database nằm trong `database/`.
- MySQL 8 lưu dữ liệu quản lý thiết bị, ánh xạ thẻ và lịch sử nghiệp vụ/audit theo schema đã được phê duyệt.
- Không lưu PIN thuần, khóa AES thuần hoặc bí mật xác thực của thẻ.
- DDL/migration phải có version và có thể chạy lặp lại theo quy ước migration được nhóm chọn sau.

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

## 7. Quyết định còn mở

- Cấu trúc Maven và plugin/toolchain dùng để build applet.
- AID, mô hình dữ liệu trên thẻ và giới hạn kích thước.
- Toàn bộ mã và encoding APDU.
- Cơ chế xác thực, PIN retry và quản lý khóa.
- Bộ bảng, khóa, index và retention policy của database.
- Packaging, logging, audit và chiến lược triển khai desktop.


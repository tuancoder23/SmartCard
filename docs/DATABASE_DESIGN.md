# Thiết kế cơ sở dữ liệu

## 1. Phạm vi

Tài liệu định hướng mô hình dữ liệu MySQL 8 cho hệ thống quản lý thiết bị. Chưa có DDL, tên bảng chính thức hay migration; các entity dưới đây là mô hình khái niệm cần xác nhận theo nghiệp vụ.

## 2. Mô hình khái niệm

| Entity dự kiến | Mục đích | Quan hệ chính |
|---|---|---|
| Equipment | Thông tin và trạng thái thiết bị | Có thể được gán cho chủ thể/thẻ theo thời gian |
| CardReference | Tham chiếu không nhạy cảm tới thẻ | Liên kết với assignment; không lưu PIN/khóa |
| Holder | Cá nhân hoặc đơn vị được cấp quyền | Có thể sở hữu nhiều assignment |
| Assignment | Lịch sử gán thiết bị/thẻ/chủ thể | Liên kết Equipment, CardReference, Holder |
| OperationAudit | Dấu vết thao tác nghiệp vụ | Tham chiếu actor, đối tượng và kết quả |

Tên entity và quan hệ đều là `TBD`; không dùng bảng này như schema triển khai.

## 3. Nguyên tắc dữ liệu

- Mỗi bảng nghiệp vụ cần primary key ổn định; chiến lược ID là `TBD`.
- Foreign key và uniqueness phải phản ánh invariant đã được nghiệp vụ xác nhận.
- Thời gian lưu theo một chuẩn thống nhất; timezone, precision và cách biểu diễn là `TBD`.
- Trạng thái nên có domain rõ ràng, tránh chuỗi tự do không kiểm soát.
- Dùng transaction cho thao tác thay đổi nhiều bản ghi có cùng invariant.
- Index xuất phát từ truy vấn thực tế và được kiểm chứng bằng execution plan.
- Quy tắc xóa mềm, retention, archive và ẩn danh hóa là `TBD`.

## 4. Dữ liệu nhạy cảm

Database không được lưu:

- PIN dạng rõ hoặc PIN mặc định.
- Khóa AES dạng rõ, master key hoặc vật liệu dẫn xuất khóa chưa được bảo vệ.
- Mật khẩu database trong DDL, migration, seed hoặc source code.
- APDU payload nhạy cảm trong audit log.

Nếu cần tham chiếu tới thẻ, ưu tiên identifier/token tối thiểu và đánh giá khả năng liên kết danh tính. Credential ứng dụng và secret phải nằm ngoài repository, do môi trường runtime hoặc secret manager cung cấp.

## 5. Audit

Audit cần ghi đủ ai thực hiện, hành động gì, đối tượng nào, thời điểm, kết quả và correlation ID nhưng phải loại bỏ/redact secret. Chính sách chống sửa đổi, retention và quyền đọc audit là `TBD`.

## 6. JDBC và migration

- Desktop truy cập database qua repository/data-access layer và JDBC.
- Kết nối phải dùng cấu hình runtime; không nhúng URL có credential.
- Dùng prepared statement cho dữ liệu đầu vào.
- Connection pool, isolation level và timeout là quyết định triển khai cần đo kiểm.
- Công cụ migration và naming convention sẽ được nhóm chọn trước khi tạo migration đầu tiên.

## 7. Quyết định còn mở

- Use case và cardinality chính xác.
- Tên bảng/cột, kiểu dữ liệu, ID strategy và constraint.
- Cách biểu diễn tham chiếu thẻ mà không làm lộ dữ liệu nhạy cảm.
- Mô hình actor/quyền và tích hợp xác thực.
- Retention, backup/restore, audit và yêu cầu tuân thủ.
- Migration tool, seed strategy và quy trình rollback/roll-forward.


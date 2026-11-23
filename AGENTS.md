# AGENTS.md

Tài liệu này quy định phạm vi phụ trách và nguyên tắc phối hợp cho toàn bộ repository.

## Phân công

### A — Smart Card

A chịu trách nhiệm:

- Kiến trúc và build của module `smartcard-applet/`.
- Java Card Classic, tính tương thích với JCKit 7.3.0.0 và giới hạn tài nguyên trên thẻ.
- Thiết kế vòng đời applet, lưu trữ bền vững, transaction và kiểm soát truy cập trên thẻ.
- Đề xuất giao thức APDU, dữ liệu lệnh/phản hồi, status word và yêu cầu bảo mật.
- Test vector phía thẻ và tài liệu hóa hành vi applet.

A không được tự chốt mã CLA/INS/P1/P2, AID, PIN mặc định, khóa AES hoặc vật liệu mật mã khi chưa có quyết định chung được ghi nhận.

### B — JavaFX và Database

B chịu trách nhiệm:

- Kiến trúc và build của module `desktop-app/` với Java 17, JavaFX 21 và Maven.
- Tích hợp reader/card qua `javax.smartcardio`, đóng gói APDU và ánh xạ lỗi cho giao diện.
- Kiến trúc JavaFX, luồng nghiệp vụ phía desktop và quản lý cấu hình ứng dụng.
- Thiết kế MySQL 8, JDBC, migration, transaction, index và truy vấn.
- Kiểm thử tích hợp giữa UI, card service và database.

B không được hardcode PIN, mật khẩu database, khóa AES hoặc vật liệu mật mã trong source code, tài nguyên, test fixture hay tài liệu.

## Phần việc dùng chung

A và B phải cùng review và chấp thuận trước khi thay đổi:

- `docs/APDU_PROTOCOL.md`, bao gồm mã lệnh, status word và encoding.
- Contract dữ liệu trao đổi giữa applet và desktop.
- Chính sách xác thực, retry counter, quản lý khóa và secure messaging.
- Thay đổi schema ảnh hưởng tới định danh thẻ, lịch sử thao tác hoặc audit.
- Version compatibility giữa applet, desktop và database.

Mọi quyết định contract phải được cập nhật vào tài liệu trước hoặc trong cùng thay đổi triển khai. Không suy đoán giá trị còn đánh dấu `TBD`.

## Quy tắc repository

- Giữ ranh giới rõ giữa `smartcard-applet/`, `desktop-app/` và `database/`.
- Không commit output build, cấu hình máy cá nhân, credential hoặc secret.
- Không đưa source code nghiệp vụ vào thay đổi chỉ nhằm dựng skeleton/tài liệu.
- Mỗi thay đổi contract phải có người phụ trách phía còn lại review.
- Không tự động commit; người thực hiện chỉ commit khi được yêu cầu rõ ràng.


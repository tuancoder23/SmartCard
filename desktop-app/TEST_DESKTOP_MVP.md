# TASK 05 — Desktop MVP Test Checklist

## 1. Quy ước kết quả

- `PASS`: đã chạy và có quan sát thực tế.
- `FAIL`: đã chạy nhưng kết quả khác mong đợi.
- `BLOCKED`: không thể chạy do môi trường/thiết bị.
- `NOT RUN`: chưa chạy.

Không đổi trạng thái thành `PASS` chỉ dựa trên review source hoặc test Applet ở
task trước. Không ghi PIN, Profile plaintext, key hoặc APDU chứa dữ liệu nhạy cảm
vào log đính kèm báo cáo.

## 2. Môi trường cần ghi nhận

```text
Ngày giờ:
Windows version:
JDK version:
Maven version:
JavaFX version:
JCIDE/JAVACOS version:
Reader name:
Applet CAP build time:
Applet instance mới: Có / Không
```

## 3. Checklist runtime

| ID | Kịch bản | Kết quả mong đợi | Trạng thái |
|---|---|---|---|
| D00 | Liệt kê PC/SC reader | Thấy reader do JAVACOS expose | PASS — thấy 2 reader, đều `card present: false` |
| D01 | Mở GUI | Cửa sổ 1180x760 hiển thị đầy đủ, không crash | NOT RUN |
| D02 | Không có reader | Danh sách rỗng và thông báo phù hợp | NOT RUN |
| D03 | Connect/Disconnect | SELECT nhận `9000`; disconnect giải phóng card | BLOCKED — reader không có card/Applet đang hoạt động |
| D04 | SELECT sai/không có Applet | Hiển thị SW/lỗi, không báo kết nối thành công | NOT RUN |
| D05 | Đọc Card ID | Hiển thị đúng 8 byte Card ID | NOT RUN |
| D06 | GET_PIN_RETRIES | Hiển thị retry counter một byte | NOT RUN |
| D07 | VERIFY_PIN đúng | Thông báo xác thực thành công; field PIN được xóa | NOT RUN |
| D08 | VERIFY_PIN sai | Hiển thị `63Cx` và số lần còn lại | NOT RUN |
| D09 | CHANGE_PIN | PIN mới dùng được; các field PIN được xóa | NOT RUN |
| D10 | GET_PROFILE_STATUS | Hiển thị chưa có/có hồ sơ theo byte `00`/`01` | NOT RUN |
| D11 | READ_PROFILE chưa PIN | Hiển thị `6982`, không điền form | NOT RUN |
| D12 | VERIFY_PIN + READ_PROFILE | Form nhận đúng Profile v1 | NOT RUN |
| D13 | Ghi/đọc tên tiếng Việt | Dữ liệu UTF-8 được giữ nguyên | NOT RUN |
| D14 | READ_PROFILE lần hai | Yêu cầu xác thực lại, nhận `6982` | NOT RUN |
| D15 | APDU/status lỗi | GUI không crash; thông báo SW dễ hiểu | NOT RUN |
| D16 | Đóng ứng dụng | Card connection và executor được giải phóng | NOT RUN |

## 4. Kiểm tra biên bổ sung

| ID | Kịch bản | Kết quả mong đợi | Trạng thái |
|---|---|---|---|
| D17 | Mã sinh viên có ký tự ngoài contract | Client từ chối trước khi gửi | NOT RUN |
| D18 | Họ tên vượt 64 byte UTF-8 | Client từ chối trước khi gửi | NOT RUN |
| D19 | Lớp vượt 32 byte UTF-8 | Client từ chối trước khi gửi | NOT RUN |
| D20 | Ngày sinh trống/không hợp lệ | Client từ chối trước khi gửi | NOT RUN |
| D21 | Rút card khi đang thao tác | Báo mất kết nối, chuyển UI về disconnected | NOT RUN |
| D22 | Đóng simulator khi đang kết nối | Báo lỗi PC/SC, không crash | NOT RUN |

## 5. Kiểm tra tự động không cần card

Khi có JDK 17 và Maven:

```powershell
Set-Location desktop-app
mvn clean test
```

Bộ test kiểm tra:

- Byte APDU của các lệnh đọc, gồm `READ_PROFILE` với `Le=00`.
- Encode/decode payload tiếng Việt đúng test vector Profile v1.
- Giới hạn byte UTF-8.
- Ánh xạ `63Cx` và status word.

Các test này không chứng minh kết nối PC/SC hoặc runtime Applet.

### Kết quả trong môi trường triển khai source hiện tại

- Compile `card/`, `model/`, `service/` và `PcscSmokeTest` bằng JDK 11 fallback:
  `PASS`.
- Self-test tạm cho APDU/Profile/status mapping/reader discovery: `8 checks passed`.
- Parse `pom.xml` và `dashboard.fxml` dưới dạng XML: `PASS`.
- `mvn test`: `NOT RUN` — máy hiện tại không có Maven trên `PATH`.
- Build/load JavaFX GUI: `NOT RUN` — máy hiện tại không có JDK 17/JavaFX dependency.

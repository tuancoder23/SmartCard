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
| D23 | Chọn ảnh JPEG/PNG | Preview nằm bên trái; ảnh được chuẩn hóa 128 × 192 | NOT RUN |
| D24 | Ghi hồ sơ có ảnh | BEGIN/chunks/COMMIT hoàn tất, GUI không treo | NOT RUN |
| D25 | VERIFY_PIN + đọc hồ sơ có ảnh | Ảnh và trường hồ sơ được phục hồi đúng | NOT RUN |
| D26 | Xóa ảnh rồi ghi hồ sơ | DELETE_PHOTO thành công, lần đọc sau hiện placeholder | NOT RUN |
| D27 | Mất kết nối giữa lúc ghi ảnh | GUI báo lỗi; applet không công bố ảnh ghi dở | NOT RUN |
| D28 | Ảnh nguồn sai định dạng/quá 20 MB | Client từ chối trước khi gửi APDU | NOT RUN |

## 4. Kiểm tra biên bổ sung

| ID | Kịch bản | Kết quả mong đợi | Trạng thái |
|---|---|---|---|
| D17 | Mã không đúng `SV` + 5..12 chữ số | Client từ chối trước khi gửi | NOT RUN |
| D18 | Họ tên vượt 64 byte UTF-8 | Client từ chối trước khi gửi | NOT RUN |
| D19 | Lớp vượt 32 byte UTF-8 | Client từ chối trước khi gửi | NOT RUN |
| D20 | Ngày sinh trống, tương lai hoặc tuổi ngoài 16..100 | Client từ chối trước khi gửi | NOT RUN |
| D29 | Mã sinh viên đã gán cho thẻ khác | MySQL từ chối trước khi gửi WRITE_PROFILE | NOT RUN |
| D30 | Thẻ đã gán cho mã sinh viên khác | MySQL từ chối trước khi gửi WRITE_PROFILE | NOT RUN |
| D31 | JPEG khai báo SOF0 khác 128 × 192 | Applet từ chối `6A80` | NOT RUN |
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
- Byte APDU Photo v1 cho begin/chunk/commit/info/read/delete.
- Encode/decode payload tiếng Việt đúng test vector Profile v1.
- Crop/resize/nén JPEG 128 × 192 và kiểm tra giới hạn 12 KiB.
- Giới hạn byte UTF-8.
- Tuổi 16..100, ngày tương lai và định dạng mã sinh viên của trường.
- Cấu hình MySQL bắt buộc không có credential mặc định trong source.
- Ánh xạ `63Cx` và status word.

Các test này không chứng minh kết nối PC/SC hoặc runtime Applet.

### Kết quả trong môi trường triển khai source hiện tại

- Compile toàn bộ desktop source bằng JDK 17/Maven: `PASS`.
- Parse `pom.xml` và `dashboard.fxml` dưới dạng XML: `PASS`.
- `mvn test`: `PASS` — Task 06 hiện có 24 test, 0 failure, 0 error.
- Compile applet source với `api_classic.jar` Java Card 3.0.4: `PASS`
  (chỉ có cảnh báo JDK 17 về `-source/-target 7`).
- Build/convert CAP và chạy GUI với JAVACOS: `NOT RUN` — cần instance simulator
  mới để xác minh EEPROM 12 KiB và runtime crypto/APDU thực tế.

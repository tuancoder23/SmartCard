# TASK 03 - PIN APDU Test

## 1. Phạm vi

Tài liệu này kiểm tra `OwnerPIN` của applet `equipmentcard` trên JAVACOS simulator. Chủ dự án xác nhận ngày 26/11/2026 rằng chức năng PIN của TASK 03 đã được kiểm thử thành công trên JCIDE/JAVACOS Simulator (`user-confirmed`). Repository chưa lưu log APDU hoặc kết quả kiểm thử tự động, vì vậy các bảng dưới đây vẫn được trình bày dưới dạng test vector và kết quả mong đợi, không đánh dấu từng test case là PASS tự động.

## 2. Cấu hình cố định

- Package AID: `F0 00 00 00 01 01`.
- Applet AID: `F0 00 00 00 01 01 00`.
- CLA ứng dụng: `80`.
- PIN demo ban đầu: ASCII `123456` = `31 32 33 34 35 36`.
- PIN mới dùng trong test: ASCII `654321` = `36 35 34 33 32 31`.
- Retry limit: 3.

## 3. Chuẩn bị

1. Clean và Build/Convert project `EquipmentCard` trong JCIDE.
2. Xác nhận build và converter không có lỗi.
3. Khởi động JAVACOS simulator và kết nối pyApduTool.
4. Nạp CAP mới, cài applet với AID `F0 00 00 00 01 01 00`.
5. Dùng một instance applet mới cho từng nhóm A, B và C dưới đây.
6. Không reset, xóa hoặc cài lại applet giữa các bước của nhóm B vì retry counter là trạng thái bền vững cần kiểm tra.

APDU SELECT dùng chung:

```text
00 A4 04 00 07 F0 00 00 00 01 01 00
```

## 4. Nhóm A - Luồng đúng và đổi PIN

Chạy trên một instance applet mới, theo đúng thứ tự:

| Thứ tự | ID | APDU / thao tác | Kết quả mong đợi |
|---:|---|---|---|
| 1 | TC01 | SELECT applet | `90 00` |
| 2 | TC02 | `80 10 00 00 08` | `01 02 03 04 05 06 07 08 90 00` |
| 3 | TC04 | `80 22 00 00 01` | `03 90 00` |
| 4 | TC03 | `80 20 00 00 06 31 32 33 34 35 36` | `90 00` |
| 5 | TC05 | `80 21 00 00 0C 31 32 33 34 35 36 36 35 34 33 32 31` | `90 00` |
| 6 | TC06 | `80 20 00 00 06 36 35 34 33 32 31` | `90 00` |
| 7 | TC07 | `80 20 00 00 06 31 32 33 34 35 36` | `63 C2` |

Kiểm tra bổ sung sau TC07:

```text
80 22 00 00 01
=> 02 90 00
```

TC05 phải dùng `OwnerPIN.check()` với PIN cũ ngay cả khi TC03 vừa xác thực thành công. Sau TC05, `OwnerPIN.update()` xóa trạng thái validated; PIN cũ không còn hợp lệ và PIN mới xác thực được.

## 5. Nhóm B - Khóa PIN

Xóa instance của nhóm A và cài một instance applet mới để PIN trở lại `123456` với đủ 3 lần thử. Sau khi bắt đầu TC08, không reset hoặc cài lại applet cho đến hết TC12.

PIN sai dùng trong nhóm này là ASCII `000000`.

| Thứ tự | ID | APDU / thao tác | Kết quả mong đợi |
|---:|---|---|---|
| 1 | TC08 | `80 20 00 00 06 30 30 30 30 30 30` | `63 C2` |
| 2 | TC09 | `80 20 00 00 06 30 30 30 30 30 30` | `63 C1` |
| 3 | TC10 | `80 20 00 00 06 30 30 30 30 30 30` | `69 83` |
| 4 | TC11 | `80 20 00 00 06 31 32 33 34 35 36` | `69 83` |
| 5 | TC12 | `80 21 00 00 0C 31 32 33 34 35 36 36 35 34 33 32 31` | `69 83` |

Kiểm tra retry counter sau TC12:

```text
80 22 00 00 01
=> 00 90 00
```

DESELECT/SELECT không được mở khóa PIN. Task 03 không có APDU mở khóa công khai.

## 6. Nhóm C - Kiểm tra APDU không hợp lệ

Dùng một instance mới để lỗi từ nhóm B không ảnh hưởng kết quả.

| ID | APDU / thao tác | Kết quả mong đợi |
|---|---|---|
| TC13 | `80 20 00 00 05 31 32 33 34 35` | `67 00` |
| TC14 | `80 7F 00 00` | `6D 00` |
| TC15 | `81 20 00 00 06 31 32 33 34 35 36` | `6E 00` |
| TC16 | `80 20 01 00 06 31 32 33 34 35 36` | `6A 86` |

Kiểm tra thêm dữ liệu PIN sai định dạng nhưng không làm giảm retry counter:

```text
80 20 00 00 06 31 32 33 34 35 41
=> 6A 80

80 22 00 00 01
=> 03 90 00
```

Kiểm tra `Le` của `GET_PIN_RETRIES`:

```text
80 22 00 00 02
=> 67 00
```

## 7. TC17 - Trạng thái validated sau DESELECT

1. Trên instance chưa bị khóa, gửi `VERIFY_PIN` đúng và nhận `90 00`.
2. DESELECT applet bằng cách SELECT applet khác hoặc reset phiên kết nối.
3. SELECT lại applet và nhận `90 00`.
4. Trong JCIDE debugger, xác nhận `ownerPin.isValidated()` là `false`.

TASK 03 chưa có lệnh nghiệp vụ yêu cầu trạng thái validated, vì vậy không thể chứng minh đầy đủ TC17 chỉ bằng APDU công khai mà không thêm một lệnh ngoài contract. Kiểm tra runtime bằng debugger kết hợp với review `deselect()` là tiêu chí của TC17 ở task này.

## 8. Bảng bao phủ tối thiểu

| ID | Kịch bản | Kết quả mong đợi |
|---|---|---|
| TC01 | SELECT Applet | `90 00` |
| TC02 | GET_CARD_ID | 8 byte + `90 00` |
| TC03 | VERIFY_PIN đúng | `90 00` |
| TC04 | GET_PIN_RETRIES ban đầu | `03 90 00` |
| TC05 | CHANGE_PIN đúng | `90 00` |
| TC06 | VERIFY_PIN mới | `90 00` |
| TC07 | PIN cũ không còn hợp lệ | `63 C2` khi bắt đầu với 3 lần |
| TC08 | PIN sai lần 1 | `63 C2` |
| TC09 | PIN sai lần 2 | `63 C1` |
| TC10 | PIN sai lần 3 | `69 83` |
| TC11 | PIN đúng khi đã bị khóa | `69 83` |
| TC12 | CHANGE_PIN khi bị khóa | `69 83` |
| TC13 | APDU có `Lc` sai | `67 00` |
| TC14 | INS không hỗ trợ | `6D 00` |
| TC15 | CLA không hỗ trợ | `6E 00` |
| TC16 | P1/P2 không hợp lệ | `6A 86` |
| TC17 | DESELECT rồi SELECT lại | Không còn trạng thái validated cũ |

## 9. Ghi log kết quả

Khi chạy thủ công, ghi lại cho từng test:

- Thời điểm build CAP.
- APDU command và response, nhưng che PIN nếu log được dùng ngoài môi trường demo.
- Kết quả đạt/không đạt.
- Phiên bản JCIDE/JAVACOS và Java Card API.
- Việc applet có được cài mới trước nhóm test hay không.

Không ghi PIN thực tế hoặc credential triển khai vào log.

# TASK 04 — AES-128 và hồ sơ sinh viên

## 1. Trạng thái kết quả

- Java compile bằng ECJ đi kèm JCIDE với `api_classic.jar` 3.0.4: **PASS ngày 26/11/2026**.
- Converter `ft222` tạo CAP/EXP/JCA: **PASS, 0 error, 0 warning ngày 26/11/2026**.
- Cài applet và chạy APDU trên JAVACOS: **CHƯA CHẠY**; tất cả response trong tài liệu này là kết quả mong đợi, không phải runtime PASS.
- Nếu install trả lỗi do `RandomData.ALG_SECURE_RANDOM`, AES-CBC hoặc AES-MAC không được simulator hỗ trợ, ghi kết quả `BLOCKED` kèm log/exception. Không thay bằng XOR, ECB hay bỏ MAC.

Không dùng dữ liệu sinh viên thật. Payload dưới đây hoàn toàn là dữ liệu giả.

## 2. Cấu hình cố định

- Package AID: `F0 00 00 00 01 01`.
- Applet AID: `F0 00 00 00 01 01 00`.
- SELECT: `00 A4 04 00 07 F0 00 00 00 01 01 00`.
- CLA: `80`.
- PIN demo ban đầu: ASCII `123456` = `31 32 33 34 35 36`.
- `WRITE_PROFILE`: INS `40`, chỉ mở trong `DEMO_PERSONALIZATION_MODE`.
- `READ_PROFILE`: INS `41`, cần PIN validated và tiêu thụ validation sau một lần đọc thành công.
- `GET_PROFILE_STATUS`: INS `42`.

Payload mẫu P1 dài 44 byte (`0x2C`):

```text
01 07 53 56 30 30 31 32 33 10 4E 67 75 79 E1 BB 85 6E 20 56 C4 83 6E 20 41 6E 08 32 30 30 34 30 31 31 35 08 43 4E 54 54 2D 4B 34 36
```

Payload P1 biểu diễn `SV00123`, `Nguyễn Văn An`, `20040115`, `CNTT-K46`.

Các APDU dùng chung:

```text
WRITE_P1
80 40 00 00 2C 01 07 53 56 30 30 31 32 33 10 4E 67 75 79 E1 BB 85 6E 20 56 C4 83 6E 20 41 6E 08 32 30 30 34 30 31 31 35 08 43 4E 54 54 2D 4B 34 36

VERIFY_DEFAULT_PIN
80 20 00 00 06 31 32 33 34 35 36

READ_PROFILE_MAX_LE
80 41 00 00 7D

GET_PROFILE_STATUS
80 42 00 00 01
```

## 3. Chuẩn bị và cách chạy trong JCIDE

1. Mở `smartcard-applet/EquipmentCard/EquipmentCard.jcsln` trong JCIDE.
2. Xác nhận Java Card API `3.0.4`, Java source/target `1.7`, converter `ft222`, Package AID và Applet AID như mục 2.
3. Chọn **Clean**, sau đó **Build/Convert**.
4. Lưu log Java compiler và converter. Không tiếp tục nếu có lỗi API hoặc verifier.
5. Khởi động JAVACOS simulator từ JCIDE.
6. Xóa instance cũ khi test yêu cầu trạng thái sạch; download CAP mới và install applet AID `F0 00 00 00 01 01 00`.
7. Kết nối pyApduTool tới virtual reader, gửi SELECT và kiểm tra `90 00`.
8. Chạy từng nhóm test theo đúng thứ tự. Test phá trạng thái hoặc khóa PIN phải dùng instance riêng.
9. Ghi lại command/response thực tế, phiên bản JCIDE/JAVACOS và việc simulator có giữ instance sau reset hay không. Không ghi key, plaintext thật hoặc PIN production.

## 4. Test cases

### T04_01 — AES khởi tạo thành công

Trạng thái: instance mới.

Thao tác:

1. Install applet bằng CAP mới.
2. Gửi SELECT.
3. Gửi `80 42 00 00 01`.

Mong đợi:

```text
SELECT             => 90 00
GET_PROFILE_STATUS => 00 90 00
```

Constructor tạo hai `AESKey`, `RandomData.ALG_SECURE_RANDOM`, AES-CBC cipher và AES-MAC. Vì vậy install thành công là kiểm tra runtime đầu tiên cho việc khởi tạo primitive. Nếu install thất bại do thuật toán không được JAVACOS hỗ trợ: `BLOCKED`, lưu log và không báo PASS.

### T04_02 — Mã hóa và giải mã khôi phục đúng dữ liệu

Trạng thái: instance mới đã SELECT.

```text
WRITE_P1           => 90 00
VERIFY_DEFAULT_PIN => 90 00
READ_PROFILE_MAX_LE
=> 01 07 53 56 30 30 31 32 33 10 4E 67 75 79 E1 BB 85 6E 20 56 C4 83 6E 20 41 6E 08 32 30 30 34 30 31 31 35 08 43 4E 54 54 2D 4B 34 36 90 00
```

So sánh response data byte-for-byte với P1. Không có ciphertext cố định vì khóa và IV sinh ngẫu nhiên.

### T04_03 — Ghi qua đường personalization demo hợp lệ

Trạng thái: instance mới, `DEMO_PERSONALIZATION_MODE=true`.

```text
WRITE_P1           => 90 00
80 42 00 00 01     => 01 90 00
```

Đây là đường demo chưa có xác thực issuer/admin. Nếu đặt `DEMO_PERSONALIZATION_MODE=false`, cùng `WRITE_P1` phải trả `69 82`; không dùng PIN sinh viên để thay thế quyền quản trị.

### T04_04 — Đọc sau xác thực PIN

Trạng thái: đã ghi P1.

```text
80 20 00 00 06 31 32 33 34 35 36 => 90 00
80 41 00 00 7D
=> <đúng 44 byte P1> 90 00
80 41 00 00 7D                     => 69 82
```

Lần đọc thứ hai bị từ chối vì lần đọc thành công đầu tiên đã gọi `OwnerPIN.reset()`.

### T04_05 — Đọc chưa xác thực bị từ chối

Trạng thái: đã ghi P1 nhưng vừa SELECT lại hoặc chưa VERIFY_PIN.

```text
80 41 00 00 7D => 69 82
```

Không được trả bất kỳ byte profile nào.

### T04_06 — UTF-8 tiếng Việt không lỗi

Dùng chính `WRITE_P1`; tên `Nguyễn Văn An` chứa `ễ = E1 BB 85` và `ă = C4 83`.

```text
WRITE_P1           => 90 00
VERIFY_DEFAULT_PIN => 90 00
READ_PROFILE_MAX_LE => <đúng P1, gồm E1 BB 85 và C4 83> 90 00
```

Client giải mã response bằng UTF-8 phải thu được đúng chuỗi ban đầu.

### T04_07 — Dữ liệu vượt kích thước bị từ chối

Payload 126 byte gồm: version `01`; studentId length `10` + 16 byte `41`; fullName length `40` + 64 byte `42`; birthDate `08 32 30 30 34 30 31 31 35`; class length `21` + 33 byte `43`.

```text
80 40 00 00 7E
01 10
41 41 41 41 41 41 41 41 41 41 41 41 41 41 41 41
40
42 42 42 42 42 42 42 42 42 42 42 42 42 42 42 42
42 42 42 42 42 42 42 42 42 42 42 42 42 42 42 42
42 42 42 42 42 42 42 42 42 42 42 42 42 42 42 42
42 42 42 42 42 42 42 42 42 42 42 42 42 42 42 42
08 32 30 30 34 30 31 31 35
21
43 43 43 43 43 43 43 43 43 43 43 43 43 43 43 43
43 43 43 43 43 43 43 43 43 43 43 43 43 43 43 43 43
=> 67 00
```

### T04_08 — Sai định dạng bị từ chối

Payload 23 byte có mã sinh viên hợp lệ và dùng UTF-8 overlong `C0 AF` trong fullName:

```text
80 40 00 00 17 01 07 53 56 30 30 31 32 33 02 C0 AF 08 32 30 30 34 30 31 31 35 01 58
=> 6A 80
```

Kiểm tra trạng thái trên instance mới:

```text
80 42 00 00 01 => 00 90 00
```

### T04_09 — Cập nhật tạo IV mới

Trạng thái: instance mới, JCIDE debugger mở được field applet.

1. Gửi `WRITE_P1` → `90 00`.
2. Ghi lại 16 byte `profileIv` và 44/48 byte đầu liên quan của `profileCiphertext` trong debugger; không đưa giá trị này vào Git/log công khai.
3. Gửi lại cùng `WRITE_P1` → `90 00`.
4. So sánh trong debugger.

Mong đợi: `profileIv` lần 2 khác lần 1; ciphertext tương ứng cũng khác. Xác suất trùng IV ngẫu nhiên 128 bit là không đáng kể. Không có APDU công khai xuất IV/key/ciphertext.

### T04_10 — SELECT/DESELECT không giữ trạng thái xác thực

Trạng thái: đã ghi P1.

```text
VERIFY_DEFAULT_PIN => 90 00
DESELECT bằng cách reset kết nối hoặc SELECT applet khác
00 A4 04 00 07 F0 00 00 00 01 01 00 => 90 00
80 41 00 00 7D => 69 82
```

Profile vẫn persistent; sau khi VERIFY_PIN lại, READ phải trả đúng P1.

### T04_11 — GET_CARD_ID vẫn hoạt động

```text
80 10 00 00 08 => 01 02 03 04 05 06 07 08 90 00
```

Chạy trước và sau WRITE_PROFILE; kết quả phải giống nhau.

### T04_12 — VERIFY_PIN, CHANGE_PIN và retry limit vẫn hoạt động

Dùng instance mới riêng cho nhóm này.

```text
80 22 00 00 01
=> 03 90 00

80 20 00 00 06 31 32 33 34 35 36
=> 90 00

80 21 00 00 0C 31 32 33 34 35 36 36 35 34 33 32 31
=> 90 00

80 20 00 00 06 36 35 34 33 32 31
=> 90 00
```

Retry regression dùng instance mới khác:

```text
80 20 00 00 06 30 30 30 30 30 30 => 63 C2
80 20 00 00 06 30 30 30 30 30 30 => 63 C1
80 20 00 00 06 30 30 30 30 30 30 => 69 83
80 22 00 00 01                   => 00 90 00
```

### T04_13 — Thay đổi trái phép được phát hiện

Không có APDU công khai để sửa ciphertext; dùng JCIDE debugger trên instance đã ghi P1:

1. Đổi một bit persistent, ví dụ `profileCiphertext[0] ^= 0x01`.
2. Gửi `VERIFY_DEFAULT_PIN` → `90 00`.
3. Gửi `80 41 00 00 7D` → `69 88`.
4. Gửi `80 42 00 00 01` → `00 90 00`.

Không được trả plaintext. Nếu debugger không cho sửa memory persistent, đánh dấu `CHƯA CHẠY`, không đánh dấu PASS chỉ từ code review.

### T04_14 — Dữ liệu sau reset simulator

1. Instance mới: gửi `WRITE_P1` → `90 00`; status → `01 90 00`.
2. Reset JAVACOS/reader nhưng không xóa instance hoặc cài lại CAP.
3. SELECT applet → mong đợi `90 00` nếu simulator giữ EEPROM image.
4. Status → mong đợi `01 90 00` nếu image được giữ.
5. VERIFY_PIN → `90 00`; READ → đúng P1 + `90 00`.

Nếu JAVACOS tạo card image mới sau reset, status có thể trở về `00` hoặc instance không còn tồn tại. Ghi rõ cấu hình và kết quả thực tế; đây là giới hạn môi trường, không được báo persistence PASS khi chưa quan sát log.

## 5. Kiểm tra biên APDU bổ sung

```text
80 40 01 00 10 <16 byte> => 6A 86
80 41 01 00 7D           => 6A 86
80 42 01 00 01           => 6A 86
80 42 00 00 02           => 67 00
81 40 00 00 10 <16 byte> => 6E 00
80 43 00 00               => 6D 00
```

## 6. Mẫu ghi kết quả thực tế

| ID | Thời điểm | APDU/thao tác | Response/log thực tế | Kết quả | Ghi chú môi trường |
|---|---|---|---|---|---|
| T04_01 | | | | NOT RUN | |
| T04_02 | | | | NOT RUN | |
| T04_03 | | | | NOT RUN | |
| T04_04 | | | | NOT RUN | |
| T04_05 | | | | NOT RUN | |
| T04_06 | | | | NOT RUN | |
| T04_07 | | | | NOT RUN | |
| T04_08 | | | | NOT RUN | |
| T04_09 | | | | NOT RUN | |
| T04_10 | | | | NOT RUN | |
| T04_11 | | | | NOT RUN | |
| T04_12 | | | | NOT RUN | |
| T04_13 | | | | NOT RUN | |
| T04_14 | | | | NOT RUN | |

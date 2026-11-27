# Định dạng hồ sơ sinh viên trên thẻ — TASK 04

## 1. Phạm vi và phiên bản

TASK 04 lưu một hồ sơ sinh viên duy nhất trong applet `equipmentcard`. Ảnh sinh viên không nằm trên thẻ. Payload rõ có phiên bản `0x01`, dùng short APDU và có kích thước tối đa 125 byte.

Các giới hạn dưới đây là giới hạn theo **byte sau khi mã hóa UTF-8**, không phải số ký tự. Client phải từ chối dữ liệu vượt giới hạn; applet kiểm tra lại toàn bộ payload và không cắt chuỗi.

## 2. Payload rõ phiên bản 1

```text
Offset biến thiên | Trường              | Kích thước        | Quy tắc
-----------------|---------------------|-------------------|---------------------------
0                | formatVersion       | 1 byte            | Bắt buộc 0x01
1                | studentIdLength     | 1 byte            | 1..16
2                | studentId           | 1..16 byte        | ASCII A-Z, a-z, 0-9, - và _
...              | fullNameLength      | 1 byte            | 1..64
...              | fullName            | 1..64 byte        | UTF-8 hợp lệ, không control/NUL
...              | birthDateLength     | 1 byte            | Bắt buộc 0x08
...              | birthDate           | 8 byte            | ASCII YYYYMMDD, ngày Gregorian hợp lệ
...              | classNameLength     | 1 byte            | 1..32
...              | className           | 1..32 byte        | UTF-8 hợp lệ, không control/NUL
```

Tổng độ dài:

```text
5 + studentIdLength + fullNameLength + 8 + classNameLength
```

- Nhỏ nhất: 16 byte.
- Lớn nhất: `5 + 16 + 64 + 8 + 32 = 125` byte.
- Không được có byte thừa sau `className`.
- UTF-8 được kiểm tra tới biên code point, gồm chống overlong encoding, surrogate UTF-8 và code point lớn hơn U+10FFFF. Vì applet nhận cả trường rồi mới kiểm tra, applet không cắt giữa chuỗi đa byte.

## 3. Ví dụ payload

Ví dụ giả, không phải dữ liệu sinh viên thật:

- Mã sinh viên: `SV001`.
- Họ tên: `Nguyễn Văn An` — 16 byte UTF-8.
- Ngày sinh: `20040115`.
- Lớp: `CNTT-K46`.

Payload dài 42 byte (`0x2A`):

```text
01
05 53 56 30 30 31
10 4E 67 75 79 E1 BB 85 6E 20 56 C4 83 6E 20 41 6E
08 32 30 30 34 30 31 31 35
08 43 4E 54 54 2D 4B 34 36
```

APDU ghi ở chế độ personalization demo:

```text
80 40 00 00 2A
01 05 53 56 30 30 31
10 4E 67 75 79 E1 BB 85 6E 20 56 C4 83 6E 20 41 6E
08 32 30 30 34 30 31 31 35
08 43 4E 54 54 2D 4B 34 36
```

## 4. Mã hóa và dữ liệu persistent

Applet sinh hai khóa AES-128 độc lập khi cài instance:

- `K_enc`: mã hóa AES-128-CBC.
- `K_mac`: AES CBC-MAC của Java Card (`ALG_AES_MAC_128_NOPAD`).

Hai khóa được sinh từ `RandomData.ALG_SECURE_RANDOM`, nằm trong đối tượng khóa persistent và không có APDU xuất khóa. Source, test vector và tài liệu không chứa giá trị khóa.

Quy trình ghi:

1. Kiểm tra đầy đủ định dạng payload rõ.
2. Thêm PKCS#7 padding thủ công tới bội số 16 byte. Với payload tối đa 125 byte, ciphertext tối đa 128 byte.
3. Sinh IV mới 16 byte bằng `ALG_SECURE_RANDOM` cho mỗi lần ghi.
4. Mã hóa bằng `ALG_AES_BLOCK_128_CBC_NOPAD`; padding đã được applet thêm trước khi gọi cipher.
5. Tính MAC bằng khóa độc lập trên thông điệp **cố định 160 byte**.
6. Chỉ đánh dấu hồ sơ hợp lệ sau khi IV, ciphertext và MAC đã được chép xong.

Thông điệp MAC cố định:

```text
0..7    domain = ASCII "PROFILE1"
8       formatVersion = 0x01
9..10   plaintextLength, unsigned big-endian short
11..12  ciphertextLength, unsigned big-endian short
13..15  0x00
16..31  IV (16 byte)
32..159 ciphertext area (128 byte; phần chưa dùng là 0x00)
```

`ALG_AES_MAC_128_NOPAD` không phải AES-CMAC. CBC-MAC chỉ an toàn trong thiết kế này vì mọi thông điệp MAC có cùng độ dài 160 byte, có domain separation và dùng khóa độc lập với khóa mã hóa. Không được tái sử dụng cơ chế này cho thông điệp độ dài biến thiên.

Dữ liệu persistent gồm:

```text
profileValid            1 trạng thái logic
profilePlaintextLength  2 byte
profileCiphertextLength 2 byte
profileIv               16 byte
profileCiphertext       128 byte
profileMac              16 byte
K_enc, K_mac            2 đối tượng AESKey 128 bit
```

Ciphertext cụ thể không có test vector cố định vì khóa và IV đều sinh ngẫu nhiên trên từng instance. Kiểm tra đúng là ghi → xác thực PIN → đọc và so sánh payload rõ, đồng thời kiểm tra lần ghi kế tiếp tạo IV/ciphertext khác trong debugger.

## 5. Tính nhất quán khi ghi

Applet dùng đánh dấu hai pha:

1. Hoàn tất validate, padding, encrypt và MAC trong RAM transient.
2. Transaction ngắn đặt `profileValid=false` và xóa các length.
3. Chép IV/ciphertext/MAC vào persistent memory.
4. Transaction ngắn ghi length và đặt `profileValid=true`.

Nếu reset hoặc lỗi xảy ra giữa bước 2 và 4, hồ sơ không được coi là hợp lệ. Một lần cập nhật bị ngắt có thể làm mất hồ sơ cũ; TASK 04 ưu tiên không công bố bản ghi ghi dở là hợp lệ hơn là rollback toàn bộ bản cũ.

## 6. Quyền đọc và ghi

- `READ_PROFILE` chỉ chạy khi `OwnerPIN.isValidated()` là `true`. Sau một lần đọc thành công, applet gọi `OwnerPIN.reset()`, nên lần đọc kế tiếp phải xác thực lại.
- `WRITE_PROFILE` trong source TASK 04 chỉ mở khi `DEMO_PERSONALIZATION_MODE=true`. Đây là đường personalization **chỉ dành cho JAVACOS simulator**, không có xác thực quản trị và không an toàn cho triển khai thực tế.
- Biết PIN sinh viên không cấp quyền ghi/cập nhật danh tính. Handler ghi không dùng trạng thái PIN làm quyền quản trị.
- Trước production phải đặt demo mode thành `false` và thay bằng giao thức issuer/admin đã được A và B phê duyệt. TASK 04 không giả định GlobalPlatform Secure Channel tự cấp quyền cho APDU nghiệp vụ.

## 7. Quy trình đọc/ghi của client

Ghi demo:

1. Encode từng trường theo quy tắc trên và tính độ dài theo byte.
2. Gửi `WRITE_PROFILE` với toàn bộ payload trong một short APDU.
3. Gọi `GET_PROFILE_STATUS`; `01 90 00` nghĩa là applet đã hoàn tất một bản ghi, không phải bằng chứng MAC vừa được kiểm tra.

Đọc:

1. Gửi `VERIFY_PIN`.
2. Gửi `READ_PROFILE` với `Le` đủ lớn.
3. Applet xác minh MAC trước, giải mã, kiểm tra PKCS#7 và kiểm tra lại định dạng.
4. Response data là chính payload phiên bản 1; client parse theo bảng ở mục 2.
5. Muốn đọc lại phải gửi `VERIFY_PIN` lần nữa.

Không ghi payload hồ sơ rõ, PIN, khóa, IV kèm ciphertext hay dữ liệu giải mã vào debug log ngoài bộ test giả được kiểm soát.

## 8. Giới hạn đã biết

- API Java Card 3.0.4 đang dùng không cung cấp AES-GCM/AES-CMAC; thiết kế dùng AES-CBC Encrypt-then-MAC cố định độ dài.
- Việc API tồn tại trong `api_classic.jar` chưa chứng minh JAVACOS runtime hỗ trợ thuật toán. Cài applet và chạy test T04_01/T04_02 là điều kiện xác nhận.
- Demo personalization chưa có xác thực issuer/admin, chống replay hay secure messaging.
- `GET_PROFILE_STATUS` chỉ trả cờ hoàn tất ghi và không đọc/tiết lộ dữ liệu cá nhân.
- Khả năng giữ EEPROM sau khi đóng/reset simulator phụ thuộc cấu hình JAVACOS và phải được ghi nhận bằng test T04_14.

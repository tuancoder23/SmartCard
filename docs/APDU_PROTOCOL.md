# Giao thức APDU

## 1. Trạng thái tài liệu

Đây là contract giữa applet và client. TASK 02 đã phê duyệt `GET_CARD_ID`. TASK 03 bổ sung `VERIFY_PIN`, `CHANGE_PIN` và `GET_PIN_RETRIES` với chính sách PIN demo được mô tả trong tài liệu này. Các giá trị contract của TASK 03 được chủ dự án phê duyệt ngày 26/11/2026. TASK 04 cấp phát `WRITE_PROFILE`, `READ_PROFILE` và `GET_PROFILE_STATUS` theo yêu cầu của chủ dự án ngày 26/11/2026. Ngày 30/11/2026, contract ảnh `Photo v1` được bổ sung đồng bộ cho applet và desktop. Ngày 05/12/2026, chủ dự án chấp thuận quy tắc mã sinh viên `SV` + 5..12 chữ số, tuổi 16..100 ở desktop và kiểm tra SOF0 128 × 192 trên applet. Ngày 13/12/2026, TASK 06 được phê duyệt với RSA-2048 CRT, SHA-256 with RSA PKCS#1 v1.5, challenge 32 byte, Card ID ngẫu nhiên persistent và MySQL làm trust store. Các lệnh ngoài danh mục vẫn giữ ở trạng thái `TBD`.

## 2. Quy ước chung

- Transport: command/response APDU qua `javax.smartcardio`.
- Byte order cho trường nhiều byte của TASK 04: big-endian. Các use case tương lai vẫn `TBD`.
- TASK 03 và TASK 04 dùng short APDU; `Lc` và `Le` được quy định riêng cho từng lệnh.
- Hỗ trợ extended-length APDU: `TBD`.
- TASK 04 dùng định dạng length-prefixed phiên bản 1, UTF-8 cho họ tên/lớp và ASCII `YYYYMMDD` cho ngày sinh; use case khác vẫn `TBD`.
- Version giao thức và cơ chế tương thích: `TBD`.

Không ghi PIN, khóa hoặc dữ liệu xác thực nhạy cảm vào log APDU.

## 3. Cấu trúc command APDU

```text
CLA | INS | P1 | P2 | [Lc] | [Data] | [Le]
```

| Trường | Ý nghĩa | Trạng thái |
|---|---|---|
| CLA | Class byte | `0x80` cho các lệnh ứng dụng đã phê duyệt |
| INS | Instruction byte | `0x10`, `0x20`, `0x21`, `0x22`, `0x40`..`0x42`, `0x50`..`0x55`, `0x60`..`0x62`; `0x63` reserved |
| P1/P2 | Tham số lệnh | TBD cho từng lệnh |
| Lc | Độ dài dữ liệu gửi | Theo APDU case đã thống nhất |
| Data | Payload | TBD cho từng lệnh |
| Le | Độ dài phản hồi mong đợi | TBD cho từng lệnh |

## 4. Cấu trúc response APDU

```text
[Data] | SW1 | SW2
```

TASK 02 và TASK 03 ưu tiên status word chuẩn ISO 7816/Java Card. `63Cx` biểu diễn PIN sai với `x` là số lần thử còn lại.

## 5. Danh mục lệnh dự kiến

Bảng này mô tả use case, không cấp phát mã.

| Use case | CLA | INS | P1/P2 | Command data | Response data | Status word |
|---|---|---|---|---|---|---|
| Chọn/khởi tạo phiên làm việc | TBD | TBD | TBD | TBD | TBD | TBD |
| `VERIFY_PIN` | `0x80` | `0x20` | `0x0000` | 6 byte PIN | Không có | Xem mục 7 |
| `GET_CARD_ID` | `0x80` | `0x10` | `0x0000` | Không có | 8 byte | Xem mục 6 |
| `CHANGE_PIN` | `0x80` | `0x21` | `0x0000` | PIN cũ + PIN mới | Không có | Xem mục 8 |
| `GET_PIN_RETRIES` | `0x80` | `0x22` | `0x0000` | Không có | 1 byte | Xem mục 9 |
| `WRITE_PROFILE` | `0x80` | `0x40` | `0x0000` | Profile v1, 22..123 byte | Không có | Xem mục 11 |
| `READ_PROFILE` | `0x80` | `0x41` | `0x0000` | Không có | Profile v1 | Xem mục 12 |
| `GET_PROFILE_STATUS` | `0x80` | `0x42` | `0x0000` | Không có | 1 byte | Xem mục 13 |
| `BEGIN_PHOTO_WRITE` | `0x80` | `0x50` | `0x0000` | Photo metadata v1, 8 byte | Không có | Xem mục 14 |
| `WRITE_PHOTO_CHUNK` | `0x80` | `0x51` | `0x0000` | Offset 2 byte + 1..224 byte JPEG | Không có | Xem mục 15 |
| `COMMIT_PHOTO` | `0x80` | `0x52` | `0x0000` | Không có | Không có | Xem mục 16 |
| `GET_PHOTO_INFO` | `0x80` | `0x53` | `0x0000` | Không có | Photo metadata v1, 8 byte | Xem mục 17 |
| `READ_PHOTO_CHUNK` | `0x80` | `0x54` | `0x0000` | Offset 2 byte + length 1 byte | JPEG rõ | Xem mục 18 |
| `DELETE_PHOTO` | `0x80` | `0x55` | `0x0000` | Không có | Không có | Xem mục 19 |
| `GET_RSA_KEY_INFO` | `0x80` | `0x60` | `0x0000` | Không có | 6 byte | Xem mục 20 |
| `GET_RSA_PUBLIC_COMPONENT` | `0x80` | `0x61` | P1 chọn component, P2=`0x00` | Không có | Modulus hoặc exponent | Xem mục 21 |
| `AUTHENTICATE_CHALLENGE` | `0x80` | `0x62` | `0x0000` | Challenge 32 byte | Chữ ký 256 byte | Xem mục 22 |
| Lấy phiên bản/capability | TBD | TBD | TBD | TBD | TBD | TBD |

Tên use case cũng có thể thay đổi sau phân tích nghiệp vụ và threat model.

## 6. Đặc tả `GET_CARD_ID`

- Mục đích: trả về định danh demo để kiểm tra applet/toolchain.
- Điều kiện trước: applet đã được SELECT.
- Command: `80 10 00 00 08`.
- P1/P2: bắt buộc `0x0000`.
- Command data: không có.
- Le: tối thiểu 8 byte; test vector chuẩn dùng `0x08`.
- Response data: đúng 8 byte Card ID sinh ngẫu nhiên một lần khi cài instance và lưu persistent. Card ID giữ nguyên qua SELECT/deselect/reset, thay đổi khi xóa và cài instance mới.
- Thành công: `90 00`.
- CLA không hỗ trợ: `6E 00`.
- INS không hỗ trợ: `6D 00`.
- P1/P2 không hợp lệ: `6A 86`.
- Command data hoặc độ dài không hợp lệ: `67 00`.
- Không có PIN, AES, authentication state hoặc thay đổi dữ liệu bền vững trong lệnh này.

## 7. Đặc tả `VERIFY_PIN`

- Command: `80 20 00 00 06 <PIN>`.
- P1/P2: bắt buộc `0x0000`.
- `Lc`: đúng `0x06`.
- Data: đúng 6 chữ số ASCII trong khoảng `0x30`-`0x39`.
- PIN demo ban đầu: ASCII `123456`, tức `31 32 33 34 35 36`.
- Thành công: `90 00`; `OwnerPIN` chuyển sang trạng thái validated và retry counter trở về 3.
- PIN sai, còn 2 lần: `63 C2`.
- PIN sai, còn 1 lần: `63 C1`.
- PIN sai làm hết lượt hoặc PIN đã bị khóa: `69 83`.
- Sai `Lc`: `67 00`.
- Data không phải 6 chữ số ASCII: `6A 80`; không gọi `OwnerPIN.check()` và không giảm retry counter.
- P1/P2 không hợp lệ: `6A 86`.

## 8. Đặc tả `CHANGE_PIN`

- Command: `80 21 00 00 0C <OLD_PIN> <NEW_PIN>`.
- P1/P2: bắt buộc `0x0000`.
- `Lc`: đúng `0x0C`.
- Data: 6 chữ số ASCII của PIN cũ, tiếp theo là 6 chữ số ASCII của PIN mới.
- PIN cũ luôn được xác minh bằng `OwnerPIN.check()`; cờ validated còn sót lại không được dùng để bỏ qua bước này.
- PIN cũ sai giảm retry counter và trả `63Cx`; nếu hết lượt trả `69 83`.
- PIN bị khóa: `69 83`; không có lệnh mở khóa công khai.
- Chỉ gọi `OwnerPIN.update()` sau khi PIN cũ đúng và PIN mới hợp lệ.
- Thành công: `90 00`. `OwnerPIN.update()` đặt PIN mới, đưa retry counter về 3 và xóa trạng thái validated.
- Sai `Lc`: `67 00`.
- PIN cũ hoặc PIN mới chứa byte ngoài `0x30`-`0x39`: `6A 80`; không gọi `OwnerPIN.check()` và không giảm retry counter.
- P1/P2 không hợp lệ: `6A 86`.

Ví dụ đổi `123456` thành `654321`:

```text
80 21 00 00 0C 31 32 33 34 35 36 36 35 34 33 32 31
```

## 9. Đặc tả `GET_PIN_RETRIES`

- Command: `80 22 00 00 01`.
- P1/P2: bắt buộc `0x0000`.
- Command data: không có.
- `Le`: đúng `0x01`.
- Response data: một byte chứa `OwnerPIN.getTriesRemaining()`.
- Trạng thái ban đầu: `03 90 00`.
- Khi PIN bị khóa: `00 90 00`.
- Command data hoặc `Le` không hợp lệ: `67 00`.
- P1/P2 không hợp lệ: `6A 86`.

## 10. Chính sách trạng thái PIN của TASK 03

- PIN có độ dài cố định 6 chữ số ASCII và retry limit bằng 3.
- `OwnerPIN` quản lý giá trị PIN, retry counter, trạng thái validated và trạng thái blocked.
- `deselect()` gọi `OwnerPIN.reset()` để xóa trạng thái validated. Phương thức này không mở khóa PIN đã blocked.
- Không gọi `resetAndUnblock()` và không cung cấp APDU mở khóa PIN.
- APDU sai độ dài, P1/P2 hoặc định dạng chữ số bị từ chối trước khi gọi `OwnerPIN.check()`, do đó không làm thay đổi retry counter.
- `GET_CARD_ID` và `GET_PIN_RETRIES` không yêu cầu trạng thái validated.
- TASK 03 chưa có giao dịch mượn/trả hoặc lệnh nghiệp vụ cần tiêu thụ trạng thái xác thực.
- PIN `123456` chỉ là dữ liệu demo cho simulator, không được dùng làm credential triển khai thực tế và không được ghi vào log runtime.

## 11. Đặc tả `WRITE_PROFILE`

- Command: `80 40 00 00 <Lc> <PROFILE_V1>`.
- P1/P2: bắt buộc `0x0000`.
- APDU case: short case 3.
- `Lc`: 22..123 byte và phải bằng đúng tổng độ dài profile.
- Data: profile v1 theo [CARD_PROFILE_FORMAT.md](CARD_PROFILE_FORMAT.md).
- Response data: không có.
- Thành công: `90 00`.
- Sai P1/P2: `6A 86`.
- `Lc` ngoài giới hạn hoặc không nhận đủ data: `67 00`.
- Version, length field, UTF-8, ngày sinh hoặc mã sinh viên không đúng `SV` + 5..12 chữ số: `6A 80`.
- Desktop từ chối ngày sinh tương lai hoặc tuổi ngoài 16..100 trước khi gửi APDU; applet không có đồng hồ tin cậy nên chỉ kiểm tra ngày Gregorian.
- Chế độ personalization demo bị tắt hoặc chưa có quyền issuer/admin: `69 82`.
- Lỗi primitive mật mã runtime không dự kiến: `6F 00`; hồ sơ mới không được đánh dấu hợp lệ.

TASK 04 bật `DEMO_PERSONALIZATION_MODE` để kiểm thử trên JAVACOS. Trong mode này, lệnh ghi không có xác thực quản trị và **không an toàn cho production**. PIN sinh viên không được dùng làm quyền thay đổi danh tính. Trước triển khai thực tế phải tắt mode này và thay bằng cơ chế issuer/admin được A và B phê duyệt; không giả định GlobalPlatform Secure Channel tự cấp quyền cho handler nghiệp vụ.

Mỗi lần ghi thành công sinh IV ngẫu nhiên mới, mã hóa AES-128-CBC với PKCS#7, rồi tính MAC bằng khóa AES độc lập. Khóa và IV không được trả về qua APDU.

## 12. Đặc tả `READ_PROFILE`

- Command: `80 41 00 00 <Le>`.
- P1/P2: bắt buộc `0x0000`.
- APDU case: short case 2.
- Command data: không có.
- Điều kiện trước: một lần `VERIFY_PIN` thành công trong selection hiện tại và trạng thái validated chưa bị tiêu thụ.
- `Le`: đủ chứa profile rõ; test tổng quát dùng `0x7D` (125 byte).
- Thành công: response data là profile v1, theo sau bởi `90 00`.
- Chưa xác thực PIN: `69 82`.
- Chưa có hồ sơ hoàn tất: `6A 88`.
- MAC, ciphertext, padding hoặc định dạng sau giải mã không hợp lệ: `69 88`; applet đánh dấu hồ sơ không hợp lệ.
- `Le` nhỏ hơn profile hoặc command có data: `67 00`.
- Sai P1/P2: `6A 86`.

Sau một lần đọc thành công, applet gọi `OwnerPIN.reset()`. Muốn đọc lần tiếp theo phải gửi lại `VERIFY_PIN`. Lỗi MAC cũng tiêu thụ trạng thái xác thực. Lỗi `Le` hoặc trạng thái chưa có hồ sơ không được coi là một lần đọc hoàn tất.

Ví dụ đọc payload mẫu sau khi xác thực:

```text
80 41 00 00 7D
=> 01 07 53 56 30 30 31 32 33 10 4E 67 75 79 E1 BB 85 6E
   20 56 C4 83 6E 20 41 6E 08 32 30 30 34 30 31 31 35
   08 43 4E 54 54 2D 4B 34 36 90 00
```

## 13. Đặc tả `GET_PROFILE_STATUS`

- Command: `80 42 00 00 01`.
- P1/P2: bắt buộc `0x0000`.
- Command data: không có.
- `Le`: đúng `0x01`.
- `00 90 00`: chưa có hồ sơ hoàn tất hoặc hồ sơ đã bị vô hiệu hóa.
- `01 90 00`: có bản ghi đã hoàn tất quy trình ghi.
- Sai data/`Le`: `67 00`.
- Sai P1/P2: `6A 86`.

Lệnh này không yêu cầu PIN, không giải mã hồ sơ và không tiết lộ dữ liệu cá nhân, IV, MAC hay khóa. Giá trị `01` là trạng thái hoàn tất ghi, không phải bằng chứng integrity vừa được kiểm tra.

## 14. Đặc tả `BEGIN_PHOTO_WRITE`

- Command: `80 50 00 00 08 <VERSION> <FORMAT> <WIDTH:2> <HEIGHT:2> <LENGTH:2>`.
- Metadata bắt buộc: version `01`, format JPEG `01`, width `00 80`, height `00 C0`, length `0004`..`3000`.
- Chỉ hoạt động khi personalization demo bật; production phải thay bằng quyền issuer/admin.
- Thành công: `90 00`; ảnh cũ bị vô hiệu hóa và một phiên ghi mới bắt đầu.
- Metadata sai: `6A 80`; sai độ dài: `67 00`; thiếu quyền: `69 82`.

## 15. Đặc tả `WRITE_PHOTO_CHUNK`

- Command: `80 51 00 00 <Lc> <OFFSET:2> <JPEG_CHUNK>`.
- `Lc`: 3..226; chunk chứa 1..224 byte.
- Offset unsigned big-endian phải đúng bằng số byte rõ đã nhận; không cho phép gap, overlap hoặc ghi lại chunk đã commit.
- Chunk chưa phải cuối phải có độ dài là bội số 16. Chunk cuối được applet thêm PKCS#7.
- JPEG phải là baseline: SOI `FF D8`, một SOF0 8-bit khai báo đúng 128 × 192, SOS và EOI `FF D9` đúng thứ tự; không có dữ liệu sau EOI.
- Thành công: `90 00`; sai phiên/offset/marker/SOF0/kích thước thật/độ dài logic: `6A 80`; sai APDU length: `67 00`.

## 16. Đặc tả `COMMIT_PHOTO`

- Command: `80 52 00 00`.
- Chỉ thành công khi đã nhận đúng tổng độ dài, JPEG streaming validator đã hoàn tất tại EOI, ciphertext/padding đã hoàn tất và MAC được tạo thành công.
- Thành công: `90 00` và `photoValid=true`.
- Chưa đủ dữ liệu hoặc không có phiên ghi: `6A 80`; lỗi mật mã runtime: `6F 00`.

## 17. Đặc tả `GET_PHOTO_INFO`

- Command: `80 53 00 00 08`.
- Yêu cầu PIN validated và ảnh đã commit.
- Applet xác minh MAC trước khi trả metadata 8 byte theo đúng định dạng của `BEGIN_PHOTO_WRITE`.
- Thành công không tiêu thụ trạng thái PIN; client dùng cùng selection để gọi nhiều `READ_PHOTO_CHUNK`.
- Chưa xác thực: `69 82`; không có ảnh: `6A 88`; lỗi integrity: `69 88`; sai Le: `67 00`.

## 18. Đặc tả `READ_PHOTO_CHUNK`

- Command: `80 54 00 00 03 <OFFSET:2> <LENGTH:1> <Le>`.
- `LENGTH`: 1..224 và `Le` phải bằng đúng `LENGTH`.
- Offset phải là bội số 16; chunk không phải cuối phải có length là bội số 16; `offset + length` không vượt plaintext length.
- Response là đúng số byte JPEG rõ được yêu cầu. Applet dùng block ciphertext trước offset làm CBC IV để hỗ trợ đọc ngẫu nhiên theo block.
- Lệnh không tiêu thụ trạng thái PIN; `READ_PROFILE` sau đó kết thúc phiên đọc logic và reset PIN.
- Chưa xác thực: `69 82`; không có ảnh: `6A 88`; tham số sai: `6A 80`; lỗi integrity/padding: `69 88`.

## 19. Đặc tả `DELETE_PHOTO`

- Command: `80 55 00 00`.
- Chỉ hoạt động khi personalization demo bật; production phải dùng quyền issuer/admin.
- Thành công: `90 00`; applet xóa trạng thái hợp lệ và metadata logic. Vùng ciphertext cũ không còn truy cập được qua APDU.
- Thiếu quyền: `69 82`; data thừa: `67 00`.

## 20. Đặc tả `GET_RSA_KEY_INFO`

- Command: `80 60 00 00 06`.
- Response cố định 6 byte: `version=01 | keyAlgorithm=01 | signatureAlgorithm=01 | keyBits=0800 | exponentLength=03`.
- `keyAlgorithm=01` là RSA; `signatureAlgorithm=01` là SHA-256 with RSA PKCS#1 v1.5.
- Thành công: `90 00`; key chưa khởi tạo: `6A 88`; sai Le/Lc: `67 00`; sai P1/P2: `6A 86`.

## 21. Đặc tả `GET_RSA_PUBLIC_COMPONENT`

- Modulus: `80 61 00 00 00`; response đúng 256 byte unsigned big-endian, bit cao nhất được đặt.
- Exponent: `80 61 01 00 03`; response đúng `01 00 01` (65537), unsigned big-endian tối thiểu.
- P2 bắt buộc `00`; P1 khác `00`/`01`: `6A 86`.
- Chỉ public modulus/exponent được xuất. Không có APDU đọc private exponent hoặc CRT parameters.
- Thành công: `90 00`; key chưa khởi tạo: `6A 88`; sai Le/Lc: `67 00`.
- Desktop dựng `RSAPublicKey`, mã hóa X.509 SubjectPublicKeyInfo DER rồi tính `SHA-256(SPKI_DER)`. Applet không trả fingerprint để tránh dùng dữ liệu tự khai báo làm trust decision.

## 22. Đặc tả `AUTHENTICATE_CHALLENGE`

- Command: `80 62 00 00 20 <CHALLENGE:32> 00`.
- Challenge do Desktop sinh mới bằng `SecureRandom` cho mỗi lần xác thực.
- Applet ký thông điệp cố định 41 byte: ASCII `SC-AUTH1` (8 byte) || protocolVersion `01` || challenge (32 byte).
- Thuật toán: RSA-2048 CRT private key persistent, SHA-256 with RSA PKCS#1 v1.5.
- Response: đúng 256 byte signature.
- Thành công: `90 00`; key chưa khởi tạo: `6A 88`; sai challenge/Le: `67 00`; sai P1/P2: `6A 86`; crypto runtime lỗi: `6F 00`.
- Lệnh chứng minh thẻ giữ private key tương ứng. Desktop chỉ chấp nhận sau khi fingerprint và toàn bộ public material khớp bản ghi `ACTIVE` trong MySQL.
- Trạng thái `REVOKED` là quyết định phía Desktop/MySQL, không phải status word của Applet.

## 23. Mẫu đặc tả lệnh tương lai

Mỗi lệnh được duyệt sau này phải mô tả đủ:

1. Tên và mục đích.
2. Điều kiện trước và trạng thái xác thực yêu cầu.
3. CLA/INS/P1/P2 đã được nhóm phê duyệt.
4. APDU case, `Lc`, `Le` và giới hạn độ dài.
5. Sơ đồ byte/TLV của command data và response data.
6. Tập status word và ý nghĩa không mơ hồ.
7. Ảnh hưởng trạng thái, transaction và retry counter.
8. Quy tắc log/redaction.
9. Test vector dương, âm và biên không chứa secret thật.

## 24. Quy trình thay đổi

Mọi thay đổi giao thức cần A và B cùng review. Implementation applet và desktop không được tự suy đoán giá trị `TBD`; contract và test vector phải được cập nhật đồng bộ.


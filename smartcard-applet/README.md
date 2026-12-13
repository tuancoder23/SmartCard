# Smart Card Applet

Source được JCIDE build nằm trong:

```text
EquipmentCard/EquipmentCard/src/equipmentcard/
```

Applet dùng package `equipmentcard`, class `equipmentcard`, Package AID `F0 00 00 00 01 01` và Applet AID `F0 00 00 00 01 01 00`. TASK 04 giữ toàn bộ lệnh TASK 02/03, bổ sung AES-128 và lưu hồ sơ sinh viên có version.

Các class hiện có:

- `equipmentcard`: Applet duy nhất, lifecycle và dispatch APDU.
- `ApduConstants`, `ApduUtils`: contract constants và short-APDU validation.
- `PinManager`: `OwnerPIN`, verify/change PIN và retry state.
- `ProfileCodec`: validation Profile v1/UTF-8/ngày sinh.
- `ProfileStorage`: encrypted record persistent và transaction metadata.
- `CryptoManager`: AES-CBC, PKCS#7, CBC-MAC và transient workspace.
- `PhotoStorage`, `PhotoCryptoManager`: lưu, mã hóa và đọc Photo v1 theo chunk.
- `JpegValidator`: kiểm tra JPEG baseline, SOF0 8-bit và kích thước thật 128 × 192.

## Build bằng JCIDE/JCKit 7.3

Tên menu có thể khác nhẹ giữa các bản JCIDE. Quy trình dự kiến:

1. Mở solution `EquipmentCard/EquipmentCard.jcsln` trong JCIDE.
2. Xác nhận project dùng source path `src/`, package `equipmentcard` và class `equipmentcard`.
3. Xác nhận Java Card API `3.0.4`, source/target Java `1.7` và encoding `windows-1252`.
4. Clean project rồi Build/Convert.
5. Kiểm tra log Java compiler và Converter/Verifier không có lỗi.
6. Kiểm tra JCA sinh ra vẫn chứa đúng Package AID và Applet AID nêu trên.
7. Khởi động JAVACOS simulator, nạp CAP mới và cài lại applet trước khi chạy trọn bộ test trạng thái PIN.

Các file `.class`, `.cap`, `.exp` và `.jca` là build output và không được commit.

Refactor nhiều class thay đổi class/object layout của CAP. Không thực hiện package
upgrade trên instance cũ; với simulator cần xóa instance, download CAP mới và cài
lại. AID, APDU contract và encrypted record format không đổi, nhưng key/profile
của instance cũ không có cơ chế migration.

## Test bằng pyApduTool

1. Khởi động JCIDE simulator/JCVM.
2. Mở `pyApduTool`, chọn reader ảo tương ứng và Connect.
3. Nếu applet chưa được load/install, dùng tab Manager để chọn CAP, Download và Install với AID đã duyệt.
4. SELECT applet bằng AID thực tế:

   ```text
   00 A4 04 00 <Lc> <APPLET_AID>
   ```

   Kết quả mong đợi: `90 00`.

5. Gửi `GET_CARD_ID`:

   ```text
   80 10 00 00 08
   ```

   Kết quả mong đợi:

   ```text
   01 02 03 04 05 06 07 08 90 00
   ```

   Đây là tám byte Card ID demo đã được kiểm thử ở TASK 02.

6. Kiểm tra lỗi:

   ```text
   81 10 00 00 08  -> 6E 00 (CLA không hỗ trợ)
   80 11 00 00 08  -> 6D 00 (INS không hỗ trợ)
   80 10 01 00 08  -> 6A 86 (P1/P2 không hợp lệ)
   ```

## PIN demo của TASK 03

- PIN ban đầu: ASCII `123456`.
- Độ dài cố định: 6 byte chữ số ASCII.
- Retry limit: 3.
- Không có lệnh mở khóa PIN công khai. Khi PIN bị khóa, cần xóa/cài lại instance applet trong môi trường demo để chạy lại bộ test từ trạng thái sạch.
- Không ghi PIN hoặc command data chứa PIN vào log ứng dụng.

Các APDU chính:

```text
80 20 00 00 06 31 32 33 34 35 36
    VERIFY_PIN 123456

80 21 00 00 0C 31 32 33 34 35 36 36 35 34 33 32 31
    CHANGE_PIN từ 123456 thành 654321

80 22 00 00 01
    GET_PIN_RETRIES
```

Chi tiết thứ tự kiểm thử và các test phá hủy trạng thái nằm trong `tests/TASK03_PIN_TEST.md`.

## AES và hồ sơ sinh viên của TASK 04

- AES-128-CBC với PKCS#7 padding thủ công.
- Khóa mã hóa và khóa MAC được sinh độc lập bằng `RandomData.ALG_SECURE_RANDOM` khi cài applet; không hardcode và không xuất qua APDU.
- IV 16 byte mới cho mỗi lần ghi.
- Integrity dùng `ALG_AES_MAC_128_NOPAD` trên envelope cố định 160 byte với khóa độc lập. Đây là CBC-MAC cố định độ dài, không phải AES-CMAC.
- `WRITE_PROFILE` (`80 40`) chỉ mở trong personalization mode dành cho simulator; chưa có xác thực issuer/admin an toàn cho production.
- `READ_PROFILE` (`80 41`) yêu cầu `VERIFY_PIN` và tiêu thụ trạng thái validated sau một lần đọc thành công.
- `GET_PROFILE_STATUS` (`80 42`) chỉ trả cờ `00`/`01`, không trả dữ liệu cá nhân hay vật liệu mật mã.

Định dạng byte và giới hạn trường nằm trong `../docs/CARD_PROFILE_FORMAT.md`; contract APDU nằm trong `../docs/APDU_PROTOCOL.md`; hướng dẫn test chi tiết nằm trong `tests/TASK04_AES_TEST.md`.

Sau refactor ngày 27/11/2026, compile bằng ECJ và converter/verifier `ft222` đi
kèm JCIDE hoàn tất với `0 errors, 0 warnings`. CAP baseline dựng lại từ source cũ
là 15.045 byte; CAP sau refactor là 18.210 byte (+3.165 byte, khoảng 21,0%) do
metadata/method table của các helper class. AID trong JCA vẫn giữ nguyên. Cài/chạy
AES trên JAVACOS vẫn là `NOT RUN`; không coi compile/converter là bằng chứng
runtime primitive được simulator hỗ trợ.

Host-side regression cho validation Profile v1:

```powershell
javac -d out `
  EquipmentCard/EquipmentCard/src/equipmentcard/ProfileCodec.java `
  tests/java/equipmentcard/ProfileCodecTest.java
java -cp out equipmentcard.ProfileCodecTest
```

Kết quả hiện tại: `ProfileCodecTest: 5 checks passed`. Test này không thay thế
APDU runtime test trên JAVACOS.

Chủ dự án xác nhận ngày 26/11/2026 rằng chức năng PIN của TASK 03 đã được kiểm thử thành công trên JCIDE/JAVACOS Simulator (`user-confirmed`). Repository chưa chứa log APDU hoặc kết quả tự động; các response trong tài liệu kiểm thử vẫn là test vector mong đợi, không phải báo cáo PASS tự động.

## RSA Authentication của TASK 06

- Instance mới sinh Card ID ngẫu nhiên 8 byte và RSA CRT-2048 key pair persistent khi install.
- `GET_RSA_KEY_INFO` (`80 60`), `GET_RSA_PUBLIC_COMPONENT` (`80 61`) và `AUTHENTICATE_CHALLENGE` (`80 62`) theo `docs/APDU_PROTOCOL.md`.
- Public exponent được khóa ở 65537; private CRT parameters không có APDU xuất.
- Applet ký `SC-AUTH1 || 01 || challenge32` bằng SHA-256 with RSA PKCS#1 v1.5.
- Desktop tự dựng X.509 SPKI, tính SHA-256 fingerprint, đối chiếu MySQL rồi mới chấp nhận chữ ký.
- Test vector và điều kiện runtime nằm trong `tests/TASK06_RSA_TEST.md`.


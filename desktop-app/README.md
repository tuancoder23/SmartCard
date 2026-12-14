# JavaFX Desktop MVP

Ứng dụng TASK 05 dùng Java 17, JavaFX 21, Maven và `javax.smartcardio` để
giao tiếp trực tiếp với Applet qua PC/SC. AES/MAC được thực hiện trên thẻ; desktop
encode/decode Profile v1 và chuẩn hóa ảnh JPEG Photo v1 theo contract hiện có.

## Chức năng

- Liệt kê và chọn PC/SC reader.
- Kết nối, SELECT Applet và ngắt kết nối an toàn.
- Đọc Card ID và trạng thái hồ sơ.
- Xác thực PIN, xem retry counter và đổi PIN.
- Đọc hồ sơ sau xác thực bằng `READ_PROFILE` với `Le=00`.
- Ghi Profile v1 trong personalization mode của simulator.
- Chọn JPEG/PNG, crop giữa tỷ lệ 2:3, resize 128 × 192, nén dưới 12 KiB và
  ghi/đọc Photo v1 theo các chunk 224 byte.
- Nhật ký chỉ ghi tên thao tác/kết quả, không ghi PIN hoặc payload hồ sơ.
- Xác minh thẻ bằng RSA-2048 challenge-response sau khi public key đã được phát hành trong MySQL.

`PcscSmokeTest` vẫn được giữ làm công cụ chẩn đoán terminal/SELECT tối thiểu.

## Điều kiện Windows

1. Cài JDK 17 và đặt `JAVA_HOME` trỏ tới JDK này.
2. Cài Apache Maven 3.9+ và thêm thư mục `bin` vào `PATH`.
3. Kiểm tra:

   ```powershell
   java -version
   javac -version
   mvn -version
   ```

4. Đảm bảo Windows Smart Card service đang chạy:

   ```powershell
   Get-Service SCardSvr
   Start-Service SCardSvr
   ```

OpenJFX được Maven tải từ các dependency trong `pom.xml`; không cần cài JavaFX
SDK riêng. Tham khảo [OpenJFX Maven](https://openjfx.io/openjfx-docs/maven),
[Apache Maven trên Windows](https://maven.apache.org/guides/getting-started/windows-prerequisites.html)
và [Temurin JDK 17](https://adoptium.net/temurin/releases/?version=17).

## Cấu hình MySQL và kiểm tra trùng mã sinh viên

Chạy Flyway theo hướng dẫn trong `../database/README.md`, sau đó cung cấp cấu hình
bằng biến môi trường của tiến trình desktop:

```powershell
$env:SMARTCARD_DB_URL = "jdbc:mysql://localhost:3306/smartcard"
$env:SMARTCARD_DB_USER = "<runtime-user>"
$env:SMARTCARD_DB_PASSWORD = "<runtime-password>"
```

Không ghi giá trị thật vào source hoặc commit file cấu hình local. Khi ghi hồ sơ,
desktop dùng Card ID 8 byte để bảo đảm một mã sinh viên chỉ thuộc một thẻ và một
thẻ chỉ thuộc một mã. Ghi/cập nhật lại đúng cặp mã-thẻ được phép.

## Build và chạy

```powershell
Set-Location desktop-app
mvn clean test
mvn javafx:run
```

Trước lần chạy Task 07 đầu tiên trên database Task 06, sao lưu schema và chạy
Flyway theo [`../database/README.md`](../database/README.md). JavaFX có thêm tab
**Quản lý MySQL** cho CRUD sinh viên, thiết bị, người dùng và phiếu mượn nhiều
thiết bị. Task 08 mở Login trước Dashboard, dùng Argon2id, giữ khả năng xác minh
PBKDF2 cũ rồi tự nâng cấp hash, và áp dụng RBAC tại service layer.

Sau khi migrate schema đến version 6, tạo Admin đầu tiên trong terminal tương tác:

```powershell
mvn compile
mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java `
  "-Dexec.mainClass=com.smartcard.equipment.security.AdminBootstrapTool"
```

CLI từ chối chạy nếu database đã có bất kỳ ADMIN nào. Tạo tài khoản STUDENT trong
tab **Người dùng** phải nhập mã sinh viên tồn tại. Với tài khoản STUDENT cũ chưa
liên kết, mật khẩu vẫn được xác minh/nâng cấp nhưng Login không tạo session; ADMIN
dùng nút **Liên kết STUDENT đã chọn** để hoàn tất liên kết.

Luồng mượn Task 08: nhập/chọn sinh viên (STUDENT bị khóa về chính mình), kết nối
thẻ, nhập PIN ở tab PIN, bấm **Cấp quyền mượn (RSA + PIN)**, rồi tạo phiếu trong
60 giây. Bằng chứng chỉ dùng một lần và mất hiệu lực khi logout/ngắt thẻ.

MySQL integration test dùng database riêng `smartcard_test`:

```powershell
mvn -Pmysql-it verify
```

Chi tiết kiểm thử nằm trong [`TEST_TASK07_DATABASE.md`](TEST_TASK07_DATABASE.md).
Checklist Task 08 nằm trong [`TEST_TASK08_SECURITY.md`](TEST_TASK08_SECURITY.md).

Maven cần truy cập Maven Central trong lần build đầu để tải JavaFX và JUnit.

## Chuẩn bị JAVACOS

1. Mở solution JCIDE của `smartcard-applet` và Build/Convert.
2. Khởi động JAVACOS Simulator và virtual PC/SC reader.
3. Xóa instance cũ nếu CAP vừa thay đổi, download CAP và install Applet bằng AID
   đã phê duyệt trong project.
4. Kiểm tra virtual reader xuất hiện trong Windows/pyApduTool.
5. Chạy GUI, bấm **Làm mới**, chọn reader rồi bấm **Kết nối**.
6. GUI chỉ báo kết nối thành công sau khi SELECT Applet nhận `9000`.

Nếu reader không xuất hiện, đây là blocker PC/SC/JAVACOS; ứng dụng không tạo mock
hoặc HTTP bridge để thay thế.

## Luồng demo

1. Kết nối và đọc mã thẻ.
2. Kiểm tra trạng thái hồ sơ và số lần thử PIN.
3. Nhập PIN demo đang cấu hình trên instance Applet; giá trị PIN không nằm trong
   desktop source hoặc tài liệu này.
4. Xác thực rồi đọc hồ sơ. Lần đọc tiếp theo phải xác thực lại.
5. Nhập mã dạng `SV` + 5..12 chữ số, ngày sinh tương ứng tuổi 16..100, hồ sơ giả;
   chọn ảnh giả ở khung bên trái rồi bấm
   **Ghi / cập nhật hồ sơ demo**.
6. Xác thực lại và bấm **Đọc hồ sơ**. GUI đọc ảnh trước, đọc Profile v1 sau và
   hiển thị lại ảnh ở khung bên trái.

Không dùng dữ liệu sinh viên thật trong demo.

## Phát hành và thu hồi RSA key

Dùng database account phát hành riêng, không dùng credential người dùng cuối:

```powershell
mvn compile
java -cp "target/classes;$env:USERPROFILE\.m2\repository\com\mysql\mysql-connector-j\9.1.0\mysql-connector-j-9.1.0.jar" `
  com.smartcard.equipment.security.CardKeyAdminTool enroll "<exact-reader-name>"

java -cp "target/classes;$env:USERPROFILE\.m2\repository\com\mysql\mysql-connector-j\9.1.0\mysql-connector-j-9.1.0.jar" `
  com.smartcard.equipment.security.CardKeyAdminTool revoke "<sha256-fingerprint-hex>"
```

Enrollment lặp với đúng Card ID/key là idempotent. Key đã `REVOKED` không được tự động kích hoạt lại. GUI chỉ xác minh key `ACTIVE` và không tự động enroll.

## PC/SC smoke test

```powershell
Set-Location desktop-app
mvn compile
java -cp target/classes com.smartcard.equipment.pcsc.PcscSmokeTest
java -cp target/classes com.smartcard.equipment.pcsc.PcscSmokeTest <APPLET_AID_HEX>
```

Không thay `<APPLET_AID_HEX>` bằng placeholder nguyên văn; dùng AID cấu hình trong
JCIDE. Smoke test không thay thế checklist GUI trong `TEST_DESKTOP_MVP.md`.


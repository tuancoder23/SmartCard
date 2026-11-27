# Desktop PC/SC Smoke Test

`PcscSmokeTest` là chương trình Java SE tối thiểu để kiểm tra `javax.smartcardio`; chưa phải ứng dụng JavaFX.

## Điều kiện

- JDK 17 có `java` và `javac` trên `PATH`.
- Windows Smart Card service đang chạy.
- PC/SC reader vật lý hoặc virtual reader của JCIDE có card/applet đang hoạt động.
- Applet AID đã được dự án phê duyệt và khớp với AID dùng khi install.

## Chạy bằng Maven

```powershell
Set-Location desktop-app
mvn compile
java -cp target/classes com.smartcard.equipment.pcsc.PcscSmokeTest
java -cp target/classes com.smartcard.equipment.pcsc.PcscSmokeTest <APPLET_AID_HEX>
```

Lần chạy không có AID chỉ liệt kê terminal. Lần chạy có AID sẽ chọn terminal đầu tiên đang có card, gửi SELECT rồi gửi `80 10 00 00 08`.

## Chạy trực tiếp bằng JDK 17

```powershell
Set-Location desktop-app
javac -d out src/main/java/com/smartcard/equipment/pcsc/PcscSmokeTest.java
java -cp out com.smartcard.equipment.pcsc.PcscSmokeTest
java -cp out com.smartcard.equipment.pcsc.PcscSmokeTest <APPLET_AID_HEX>
```

Không thay `<APPLET_AID_HEX>` bằng placeholder nguyên văn; dùng AID đã cấu hình trong JCIDE.


# Smart Card Equipment Management

Nền tảng quản lý thiết bị sử dụng thẻ thông minh, gồm Java Card applet, ứng dụng desktop JavaFX và cơ sở dữ liệu MySQL.

## Công nghệ dự kiến

- Java Card Classic với JCKit 7.3.0.0
- Java 17, JavaFX 21 và Maven
- MySQL 8 và JDBC
- `javax.smartcardio` để giao tiếp APDU

## Cấu trúc repository

```text
smartcard-applet/  Project JCIDE và Java Card Applet chính
desktop-app/       Ứng dụng desktop/PCSC đang phát triển
database/          Migration MySQL cho registry mã sinh viên/thẻ
docs/              Tài liệu kiến trúc, giao thức và dữ liệu
```

## Trạng thái hiện tại

TASK 04 đã bổ sung AES-128-CBC, MAC bằng khóa độc lập và lưu một hồ sơ sinh viên có version trong package `smartcard-applet/EquipmentCard/EquipmentCard/src/equipmentcard/`. Applet giữ các lệnh TASK 02/03 và thêm `WRITE_PROFILE`, `READ_PROFILE`, `GET_PROFILE_STATUS`. Source đã được tách theo APDU, PIN, codec, crypto và persistent storage; compile/converter command line bằng toolchain đi kèm JCIDE đã thành công. TASK 05 bổ sung JavaFX Desktop MVP dùng PC/SC, gồm kết nối/SELECT, PIN và Profile v1; runtime GUI/JAVACOS cần được chạy theo checklist trong `desktop-app/TEST_DESKTOP_MVP.md`. MySQL hiện có migration tối thiểu cho registry unique mã sinh viên/thẻ; nghiệp vụ mượn/trả vẫn chưa được triển khai.

Các quyết định cần được nhóm thống nhất trước khi triển khai:

- Chiến lược versioning cho các lệnh APDU tương lai.
- Cơ chế xác thực issuer/admin thay cho personalization demo và secure messaging production.
- Naming convention, migration tool và cấu hình kết nối MySQL.
- Cấu trúc Maven một repository nhiều module hay các build độc lập.

## Tài liệu

- [Kiến trúc tổng thể](docs/ARCHITECTURE.md)
- [Giao thức APDU](docs/APDU_PROTOCOL.md)
- [Định dạng hồ sơ trên thẻ](docs/CARD_PROFILE_FORMAT.md)
- [Thiết kế cơ sở dữ liệu](docs/DATABASE_DESIGN.md)
- [Quy tắc cộng tác](AGENTS.md)
- [Build và test applet](smartcard-applet/README.md)
- [PC/SC smoke test](desktop-app/README.md)

## Nguyên tắc cấu hình an toàn

Không commit PIN, mật khẩu database, khóa AES hoặc vật liệu mật mã. Khi bắt đầu triển khai, các giá trị nhạy cảm phải được cung cấp từ biến môi trường, secret store hoặc cơ chế quản lý khóa được nhóm phê duyệt. Chỉ commit file cấu hình mẫu chứa tên biến và giá trị giả không nhạy cảm.

## Kiểm tra cấu trúc

Từ thư mục gốc repository, chạy PowerShell:

```powershell
Get-ChildItem -Recurse -Force | Select-Object FullName
git status --short
```


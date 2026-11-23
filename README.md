# Smart Card Equipment Management

Nền tảng quản lý thiết bị sử dụng thẻ thông minh, gồm Java Card applet, ứng dụng desktop JavaFX và cơ sở dữ liệu MySQL.

## Công nghệ dự kiến

- Java Card Classic với JCKit 7.3.0.0
- Java 17, JavaFX 21 và Maven
- MySQL 8 và JDBC
- `javax.smartcardio` để giao tiếp APDU

## Cấu trúc repository

```text
smartcard-applet/  Java Card applet (chưa khởi tạo source code)
desktop-app/       Ứng dụng JavaFX (chưa khởi tạo source code)
database/          Migration/DDL và dữ liệu mẫu (chưa khởi tạo)
docs/              Tài liệu kiến trúc, giao thức và dữ liệu
```

## Trạng thái hiện tại

Repository mới chỉ có cấu trúc và tài liệu nền tảng. Chưa có source code nghiệp vụ, Maven POM, SQL schema, mã lệnh APDU, PIN, mật khẩu hoặc khóa mã hóa.

Các quyết định cần được nhóm thống nhất trước khi triển khai:

- AID package/applet và phiên bản Java Card API thực tế đi kèm JCKit.
- Bảng mã CLA/INS/P1/P2, định dạng dữ liệu và status word của giao thức APDU.
- Chính sách xác thực, PIN retry, quản lý khóa và secure messaging.
- Naming convention, migration tool và cấu hình kết nối MySQL.
- Cấu trúc Maven một repository nhiều module hay các build độc lập.

## Tài liệu

- [Kiến trúc tổng thể](docs/ARCHITECTURE.md)
- [Giao thức APDU](docs/APDU_PROTOCOL.md)
- [Thiết kế cơ sở dữ liệu](docs/DATABASE_DESIGN.md)
- [Quy tắc cộng tác](AGENTS.md)

## Nguyên tắc cấu hình an toàn

Không commit PIN, mật khẩu database, khóa AES hoặc vật liệu mật mã. Khi bắt đầu triển khai, các giá trị nhạy cảm phải được cung cấp từ biến môi trường, secret store hoặc cơ chế quản lý khóa được nhóm phê duyệt. Chỉ commit file cấu hình mẫu chứa tên biến và giá trị giả không nhạy cảm.

## Kiểm tra cấu trúc

Từ thư mục gốc repository, chạy PowerShell:

```powershell
Get-ChildItem -Recurse -Force | Select-Object FullName
git status --short
```


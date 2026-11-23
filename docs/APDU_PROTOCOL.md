# Giao thức APDU

## 1. Trạng thái tài liệu

Đây là khung contract để A (Smart Card) và B (JavaFX/Database) cùng hoàn thiện. Chưa có mã APDU nào được phê duyệt. Mọi giá trị mã lệnh và status word dành riêng cho ứng dụng phải giữ ở trạng thái `TBD` cho tới khi nhóm chốt.

## 2. Quy ước chung

- Transport: command/response APDU qua `javax.smartcardio`.
- Byte order cho trường nhiều byte: `TBD`.
- APDU case được hỗ trợ và giới hạn `Lc`/`Le`: `TBD`, phụ thuộc card/profile thực tế.
- Hỗ trợ extended-length APDU: `TBD`.
- Encoding chuỗi, ngày giờ, số định danh và TLV: `TBD`.
- Version giao thức và cơ chế tương thích: `TBD`.

Không ghi PIN, khóa hoặc dữ liệu xác thực nhạy cảm vào log APDU.

## 3. Cấu trúc command APDU

```text
CLA | INS | P1 | P2 | [Lc] | [Data] | [Le]
```

| Trường | Ý nghĩa | Trạng thái |
|---|---|---|
| CLA | Class byte | TBD |
| INS | Instruction byte | TBD cho từng lệnh |
| P1/P2 | Tham số lệnh | TBD cho từng lệnh |
| Lc | Độ dài dữ liệu gửi | Theo APDU case đã thống nhất |
| Data | Payload | TBD cho từng lệnh |
| Le | Độ dài phản hồi mong đợi | TBD cho từng lệnh |

## 4. Cấu trúc response APDU

```text
[Data] | SW1 | SW2
```

Status word chuẩn của nền tảng chỉ được tham chiếu sau khi kiểm tra đúng Java Card/ISO profile áp dụng. Status word dành riêng cho ứng dụng: `TBD`.

## 5. Danh mục lệnh dự kiến

Bảng này mô tả use case, không cấp phát mã.

| Use case | CLA | INS | P1/P2 | Command data | Response data | Status word |
|---|---|---|---|---|---|---|
| Chọn/khởi tạo phiên làm việc | TBD | TBD | TBD | TBD | TBD | TBD |
| Xác thực chủ thẻ/người dùng | TBD | TBD | TBD | TBD | TBD | TBD |
| Đọc định danh hoặc metadata được phép | TBD | TBD | TBD | TBD | TBD | TBD |
| Ghi/cập nhật dữ liệu được phép | TBD | TBD | TBD | TBD | TBD | TBD |
| Lấy phiên bản/capability | TBD | TBD | TBD | TBD | TBD | TBD |

Tên use case cũng có thể thay đổi sau phân tích nghiệp vụ và threat model.

## 6. Mẫu đặc tả một lệnh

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

## 7. Quy trình thay đổi

Mọi thay đổi giao thức cần A và B cùng review. Implementation applet và desktop không được tự suy đoán giá trị `TBD`; contract và test vector phải được cập nhật đồng bộ.


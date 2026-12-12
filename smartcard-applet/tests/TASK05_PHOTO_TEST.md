# Test vector Photo v1 — TASK 05

## Phạm vi

Checklist này xác minh contract ảnh trong `docs/APDU_PROTOCOL.md` trên instance
JAVACOS mới. Dùng ảnh giả 128 × 192 do desktop tạo; không dùng ảnh sinh viên thật,
không ghi PIN hoặc payload JPEG vào log runtime.

## Luồng dương

1. SELECT applet.
2. Tạo JPEG 128 × 192 có độ dài `N`, với `4 <= N <= 12288`.
3. Gửi metadata:

   ```text
   80 50 00 00 08 01 01 00 80 00 C0 <N:2>
   => 90 00
   ```

4. Gửi tuần tự các chunk tối đa 224 byte. Mọi chunk trừ chunk cuối có độ dài
   chia hết cho 16:

   ```text
   80 51 00 00 <Lc> <OFFSET:2> <JPEG_CHUNK>
   => 90 00
   ```

5. Commit:

   ```text
   80 52 00 00
   => 90 00
   ```

6. Gửi `VERIFY_PIN` bằng PIN runtime của instance, sau đó đọc metadata:

   ```text
   80 53 00 00 08
   => 01 01 00 80 00 C0 <N:2> 90 00
   ```

7. Đọc tuần tự các chunk và ghép lại, đối chiếu byte-for-byte với JPEG đầu vào:

   ```text
   80 54 00 00 03 <OFFSET:2> <LENGTH:1> <Le=LENGTH>
   => <JPEG_CHUNK> 90 00
   ```

8. Gửi `READ_PROFILE` trong cùng selection để xác nhận trạng thái PIN được tiêu
   thụ sau khi cả ảnh và hồ sơ đã đọc xong.

## Luồng âm và biên

| ID | Tình huống | Kết quả mong đợi |
|---|---|---|
| P05-01 | `BEGIN` với version/format/kích thước sai | `6A 80` |
| P05-02 | `BEGIN` với length 0 hoặc lớn hơn 12.288 | `6A 80` |
| P05-03 | Chunk đầu không bắt đầu `FF D8` | `6A 80` |
| P05-04 | Offset không bằng số byte đã nhận | `6A 80` |
| P05-05 | Chunk giữa không chia hết cho 16 | `6A 80` |
| P05-06 | Chunk cuối không kết thúc `FF D9` | `6A 80` |
| P05-07 | `COMMIT` trước khi nhận đủ byte | `6A 80` |
| P05-08 | Reset giữa các chunk | `GET_PHOTO_INFO` trả `6A 88` sau xác thực |
| P05-09 | `GET_PHOTO_INFO` chưa xác thực PIN | `69 82` |
| P05-10 | `READ_PHOTO_CHUNK` có offset không chia hết 16 | `6A 80` |
| P05-11 | `READ_PHOTO_CHUNK` vượt plaintext length | `6A 80` |
| P05-12 | Sửa ciphertext/MAC bằng debugger | `69 88`, ảnh bị vô hiệu hóa |
| P05-13 | `DELETE_PHOTO` rồi đọc lại | `6A 88` sau xác thực |
| P05-14 | JPEG đúng 12.288 byte | ciphertext dài 12.304 byte, commit/read thành công |
| P05-15 | SOF0 khai báo kích thước khác 128 × 192 | Chunk chứa SOF0 trả `6A 80` |
| P05-16 | Thiếu SOF0 hoặc SOS | Chunk/`COMMIT` trả `6A 80` |
| P05-17 | Có dữ liệu sau EOI | Chunk chứa dữ liệu thừa trả `6A 80` |

## Điều kiện chấp nhận

- CAP build/convert thành công với JCKit/JAVACOS mục tiêu.
- Ghi → reset/deselect → xác thực → đọc trả đúng JPEG.
- Lần ghi mới sinh IV/ciphertext khác dù JPEG giống nhau.
- Không có build output, ảnh, PIN, khóa, IV/ciphertext hoặc APDU payload nhạy cảm
  được commit vào repository.

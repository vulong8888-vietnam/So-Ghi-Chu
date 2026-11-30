# Ghi chú / Notes (Android, Kotlin + Jetpack Compose + Room)

Mở thư mục này bằng Android Studio (Koala trở lên) → chờ Gradle sync → Run ▶ hoặc
Build > Build APK(s). Yêu cầu JDK 17, Android 7.0+ (minSdk 24).

Tính năng: nhiều sổ (mỗi sổ có tên + màu bìa), mỗi sổ chứa số trang không giới hạn;
trang có thể ghim, chọn loại giấy (trắng, kẻ dòng, kẻ ô, chấm, giấy học sinh có lề, Cornell; mỗi sổ có giấy mặc định), tìm kiếm, 7 màu, nhãn + lọc, danh sách việc có ô tick, nhắc nhở theo ngày giờ (thông báo, giữ sau khi khởi động lại máy),
tự lưu, offline (Room, có migration từ bản 1), giao diện sáng/tối + Material You, tiếng Anh/Việt tự theo máy.

Sao lưu đám mây: nút ⚙ ở màn hình sổ → chọn nơi lưu (Google Drive, Dropbox, OneDrive… qua bộ chọn tệp của Android),
"Sao lưu ngay", bật tự động mỗi ngày (WorkManager), hoặc khôi phục từ tệp .json. Không cần khóa API.

Viết tay (kèm đường thẳng, chữ nhật, elip; hình thu nhỏ nét vẽ trên thẻ trang): bấm biểu tượng bút trên thanh trên cùng của một trang → chọn bút (bi, mực, chì, lông, dạ quang), tẩy,
màu mực (bảng màu + màu tùy chọn), cỡ nét, hoàn tác/làm lại. Nét vẽ lưu cùng trang và có trong sao lưu.

Quản lý trang: menu ⋮ trên mỗi trang → chuyển sang sổ khác / xuất PDF / xóa; nhấn giữ một trang rồi kéo để đổi thứ tự
(khi không tìm kiếm/lọc). Menu ⋮ trên mỗi sổ → xuất cả sổ ra PDF (khổ A4, giữ chữ, loại giấy và nét viết tay).

Widget ghi chú nhanh: nhấn giữ màn hình chính → Widget → "Ghi chú" (4×2): nút Ghi nhanh / Vẽ nhanh + 3 trang gần nhất.
Khóa sổ: menu ⋮ trên sổ → "Khóa sổ" (vân tay, hoặc khóa màn hình nếu máy không có vân tay). Sổ khóa tự khóa lại khi rời app
quá 30 giây, chặn chụp màn hình, và ẩn nội dung ở widget/thông báo. Tệp sao lưu & PDF không mã hóa.

Chia sẻ ảnh: menu ⋮ trên trang (hoặc bảng "Kiểu trang" khi đang soạn) → "Chia sẻ dưới dạng ảnh" → chọn ứng dụng nhận (PNG).

Tìm kiếm: ô tìm trong từng sổ (tiêu đề, nội dung, nhãn; không phân biệt dấu tiếng Việt; tô sáng chỗ khớp + đoạn trích)
và ô tìm ở màn hình danh sách sổ để tìm trong tất cả các sổ (bỏ qua sổ đã khóa chưa mở khóa).

Tìm trong trang: biểu tượng kính lúp trên thanh trên cùng khi đang soạn → gõ từ cần tìm, chỗ khớp được tô sáng,
bấm ↑/↓ (hoặc phím Tìm trên bàn phím) để nhảy giữa các kết quả; không phân biệt dấu tiếng Việt.

Mã hóa sao lưu: ⚙ → Sao lưu đám mây → "Bảo vệ bản sao lưu bằng mật khẩu" (AES-256-GCM, khóa từ mật khẩu qua PBKDF2-HMAC-SHA256 150.000 vòng).
Mật khẩu được cất trong Android Keystore để sao lưu tự động chạy được; quên mật khẩu thì không khôi phục được.
Đổi tên sổ: menu ⋮ trên sổ → "Sửa sổ", hoặc chạm vào tên sổ khi đang ở trong sổ.

Ảnh trên trang: trong trang, nhấn "Thêm ảnh" → chụp bằng camera hoặc chọn từ thư viện. Chạm ảnh để chọn, kéo để di chuyển, kéo chấm góc dưới-phải để đổi cỡ, nút × để xóa.
Ảnh được thu nhỏ (tối đa 1600 px) và lưu riêng trong app; có trong PDF, ảnh chia sẻ và bản sao lưu (làm tệp sao lưu nặng hơn).
Chỉnh ảnh: chọn ảnh rồi dùng ↻ (xoay 90°), ✂ (cắt: kéo bốn góc / kéo vùng chọn), chấm góc dưới-phải (đổi cỡ), × (xóa). Danh sách trang hiện hình thu nhỏ của ảnh.

## Build trên GitHub

1. Tạo repository mới trên GitHub (không tick thêm README/.gitignore), rồi trong thư mục dự án:
   ```
   git init -b main
   git add .
   git commit -m "GhiChu"
   git remote add origin https://github.com/<tên-bạn>/<repo>.git
   git push -u origin main
   ```
2. Vào tab **Actions** → workflow **Build APK** tự chạy (khoảng 5–10 phút lần đầu). Xong, mở lần chạy đó → mục **Artifacts** → tải **GhiChu-debug-apk**, giải nén, cài `app-debug.apk` lên điện thoại (cho phép cài từ nguồn không xác định).
3. Chạy lại bất cứ lúc nào: Actions → Build APK → **Run workflow**.

### Phát hành bản có link tải
Đẩy một tag: `git tag v3.2 && git push origin v3.2`. Workflow **Release APK** tạo Release kèm `GhiChu.apk`.

### Ký bằng khóa riêng (tùy chọn, nên dùng để cập nhật app về sau)
```
keytool -genkeypair -v -keystore release.jks -alias ghichu -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.jks > keystore.b64      # macOS: base64 -i release.jks -o keystore.b64
```
Trong repo: Settings → Secrets and variables → Actions → thêm 4 secret: `KEYSTORE_BASE64` (nội dung keystore.b64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` (ví dụ ghichu), `KEY_PASSWORD`. Hãy tự giữ kỹ tệp release.jks; mất khóa thì không cập nhật đè được bản đã cài. Không đưa release.jks lên GitHub.

Giao diện: nhấn 🎨 ở màn hình danh sách sổ → chọn Sáng / Tối / Theo hệ thống và màu giao diện (theo hình nền Android 12+, Tím, Xanh dương, Xanh lá, Cam, Hồng, Xám). Màu nền, thẻ và màu nhấn đổi theo.

Giao diện hiện đại (v3.5): bo góc lớn, thẻ phẳng (không đổ bóng), ô tìm kiếm dạng viên thuốc, tiêu đề đậm gọn, thanh công cụ dưới trang là một thanh nổi cuộn ngang, thẻ sổ có số trang trong viên thuốc nhỏ.

# HUD Center 0.3

Gộp ba ứng dụng cho Android box trên ô tô (Android 13):

| Phần | Nguồn | Gói code |
|---|---|---|
| Kết nối HUD và Bluetooth | AutoCast HUD 2.8.2 (`eb7ea52`) | `com.example.autocast` |
| Duplicate / Extend, nút nổi, VietMap | HUD Switch 0.6 (`1b43819`) | `com.hudswitch.test` |
| Vòng tốc độ GPS | GPS Speed Overlay 1.4 (`510089b`) | `com.example.gpsspeedoverlay` |
| Màn hình chính | mới | `com.hudcenter.app` |

- applicationId: `com.hudcenter.app`, minSdk 29, targetSdk 33
- Tên gói code cũ được giữ để dễ so với ba dự án gốc.

## Lời chào chủ xe

Khi box khởi động, app hiện hình xe Captiva, tên chủ xe (mặc định "Anh Huệ") và một lời chúc ngẫu nhiên trong 8 giây;
chạm để đóng sớm. Đổi tên, tắt hoặc xem thử ở màn hình chính. Phần kết nối HUD tự đợi lời chào đóng rồi mới chạy.

- Lời chúc: danh sách `WISHES` trong `Welcome.kt`.
- Hình được dựng từ ảnh xe `art/crop.png` bằng `python art/make.py art` (cần `opencv-python`, `numpy`, `Pillow`), rồi lưu thành `res/drawable-nodpi/welcome_*.webp`.

## Chống khởi động lại liên tiếp

`BootGuard` ghi mỗi lần box khởi động và việc app làm ngay trước đó (màn hình chính > Nhật ký khởi động).
Sau hai lần khởi động lại sớm liên tiếp (chạy dưới 4 phút), lần kế tiếp vào chế độ an toàn: không tự nối HUD,
không tự vào Extend. Lần khởi động sau đó lại bình thường nếu box đã chạy ổn định.

## Lộ trình

1. **Bản 0.1–0.3 (hiện tại):** ba phần nằm trong một app, cách hoạt động giữ như cũ.
2. Gộp hai dịch vụ Trợ năng và ba bộ khởi động.
3. Điều phối thứ tự: nối HUD → Bluetooth → Extend → vòng tốc độ.
4. Một màn hình cài đặt chung.

## Cài lên box

1. Tắt hoặc gỡ ba app cũ. Màn hình chính của HUD Center nhắc nếu app cũ còn bật.
2. Cài APK, rồi cấp quyền: hiển thị trên ứng dụng khác, vị trí (Cho phép mọi lúc), Thiết bị ở gần.
3. Trong Trợ năng, bật **cả hai** dịch vụ `HUD Center – Tự chọn HUD và Bluetooth` và `HUD Center – chiếu cửa sổ nổi`.
   Nếu bị mờ: Cài đặt > Ứng dụng > HUD Center > ⋮ > Cho phép chế độ cài đặt bị hạn chế.
4. Đặt lại các tùy chọn; cài đặt của app cũ không tự chuyển sang.

## Build

Mở bằng Android Studio, hoặc chạy `gradlew.bat assembleRelease`. APK release ký bằng khóa debug của máy build;
build trên máy khác sẽ ra khóa khác và không cài đè được.

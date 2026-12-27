# HUD Center 0.4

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
chạm để đóng sớm. Đổi tên và xem thử ở mục Lời chào, bật / tắt ở Trang chính. Phần kết nối HUD tự đợi lời chào đóng rồi mới chạy.

- Lời chúc: danh sách `WISHES` trong `Welcome.kt`.
- Hình được dựng từ ảnh xe `art/crop.png` bằng `python art/make.py art` (cần `opencv-python`, `numpy`, `Pillow`), rồi lưu thành `res/drawable-nodpi/welcome_*.webp`.

## Chống khởi động lại liên tiếp

`BootGuard` ghi mỗi lần box khởi động và việc app làm ngay trước đó (mục Nhật ký).
Sau hai lần khởi động lại sớm liên tiếp (chạy dưới 4 phút), lần kế tiếp vào chế độ an toàn: không tự nối HUD,
không tự vào Extend. Lần khởi động sau đó lại bình thường nếu box đã chạy ổn định.

## Thứ tự khi khởi động

`BootReceiver` là bộ khởi động duy nhất, `Coordinator` giữ thứ tự: lời chào → nối HUD → Bluetooth → Extend → vòng tốc độ
và VietMap sang HUD. Extend chỉ chạy khi phần kết nối đã xong (hoặc hết giờ), nên hai phần không tranh nhau màn hình.
Các bước và giờ chạy nằm ở mục Nhật ký, và có trong file nhật ký khi xuất ra.

## Cấu trúc

- `HomeActivity`: màn hình duy nhất, mỗi mục là một `Panel` (Trang chính, Kết nối, Hiển thị, Tốc độ, Lời chào, Nhật ký).
- `Permissions`: xin mọi quyền ở một chỗ.
- `HudAccessibilityService`: dịch vụ Trợ năng duy nhất; `VietmapMirror` chạy bên trong nó.
- Mã nguồn bản 0.3 (trước khi gộp): tag `v0.3`.

## Cài lên box

1. Tắt hoặc gỡ ba app cũ. Màn hình chính của HUD Center nhắc nếu app cũ còn bật.
2. Cài APK, rồi cấp quyền: hiển thị trên ứng dụng khác, vị trí (Cho phép mọi lúc), Thiết bị ở gần.
3. Trong Trợ năng, bật dịch vụ `HUD Center – Nối HUD, Bluetooth và chiếu VietMap` (từ 0.4 chỉ còn một dịch vụ).
   Nếu bị mờ: Cài đặt > Ứng dụng > HUD Center > ⋮ > Cho phép chế độ cài đặt bị hạn chế.
4. Đặt lại các tùy chọn; cài đặt của app cũ không tự chuyển sang.

## Build

Mở bằng Android Studio, hoặc chạy `gradlew.bat assembleRelease`. APK release ký bằng khóa debug của máy build;
build trên máy khác sẽ ra khóa khác và không cài đè được.

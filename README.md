# HUD Center 0.6 • Chỉ biển giới hạn tốc độ

Bản này thay đổi phần chiếu VietMap Live khi dùng Extend. Mã nguồn và APK 0.5 vẫn ở thư mục HudCenter_v0_5. APK 0.6 dùng cùng mã gói, tăng versionCode lên 6. Giữ lại bản cũ không đảm bảo Android cho cài hạ phiên bản mà vẫn giữ cài đặt.

## Cách dùng trên Android Box 13

1. Khi xe đỗ, cài cập nhật APK 0.6 và kiểm tra Trợ năng của HUD Center. Mở thanh bong bóng ngang VietMap Live trên màn hình xe, để toàn bộ thanh trong màn hình, không để cửa sổ khác che lên.
2. Kết nối HUD, chọn Extend, bật VietMap Live khi Extend. Trong Hiển thị → Nguồn VietMap chọn Chỉ biển giới hạn tốc độ. Bản 0.6 tự chọn mục này khi nâng từ Tự động hoặc Ảnh. Nếu đang dùng Chỉ đọc trực tiếp, lựa chọn đó được giữ để tránh tự bật chụp ảnh.
3. Chọn Căn biển. Khung xem trước là phần ảnh sẽ đưa lên HUD. Mặc định tâm ở 83% chiều ngang, 50% chiều cao của bong bóng, đường kính 96% chiều cao. Căn sao cho thấy đủ cả viền đỏ và không lẫn số tốc độ GPS. Nếu chỉ thấy ! trên VietMap thì HUD cũng phải hiện !.
4. Kích thước trên HUD mặc định 125%, có thể chỉnh từ 50% đến 300%. Mục này thay đổi kích thước trên HUD, giữ nguyên vùng lấy ảnh. Bấm Lưu để giữ cài đặt, Hủy để quay lại hoặc Mặc định để căn lại.
5. Khi di chuyển bong bóng, vị trí biển trên HUD đi theo vị trí tương đối trên màn hình xe. Muốn xem cả thanh, chọn Ảnh toàn bong bóng.

## Phạm vi và kiểm tra

- Dùng ảnh thật, không nhận dạng ký tự hoặc suy đoán giá trị biển. API Trợ năng của Android 13 vẫn lấy khung hình màn hình chính. Chỉ phần tròn trong vùng đã căn được vẽ, không lưu ảnh ra tệp. Chế độ biển không duyệt cây nhãn VietMap. Tần suất yêu cầu chụp tối đa 2 lần/giây.
- Ứng dụng cần đúng một cửa sổ VietMap nằm trọn trong màn hình, có tỷ lệ ngang từ 1,55 đến 5 lần chiều cao. Nếu không đáp ứng, ứng dụng ẩn biển và báo trạng thái. Khi đó xem Chẩn đoán VietMap để biết kích thước cửa sổ.
- Vùng cắt dựa trên bố cục. Nếu VietMap thay đổi bố cục hoặc bị che, ảnh có thể sai. Đối chiếu trực tiếp với bong bóng thật, kiểm tra khi tắt bong bóng, đổi chế độ và kết nối lại HUD. Khi không nhận ảnh mới, ứng dụng ẩn ảnh cũ sau khoảng 2,3 giây.
- Chưa kiểm thử phần cứng thực tế. Bản này không thay đổi thuật toán GPS, Bluetooth và quá trình khởi động.

## Tài liệu phiên bản trước

# HUD Center 0.5 • VietMap Live trên HUD

Bản thử cho Android Box 13. Cài cập nhật APK 0.5 lên bản 0.4 cùng chữ ký. Giữ nguyên thư mục gốc. Bản sao 0.4 lưu mã nguồn và APK, không chứa dữ liệu cài đặt trên box. Android có thể từ chối cài hạ phiên bản. Trước khi thử nên ghi lại các tùy chọn quan trọng, không gỡ ứng dụng nếu cần giữ dữ liệu.

## Kiểm tra khi xe đang đỗ

1. Bật Trợ năng cho HUD Center và bật bong bóng của VietMap Live trên màn hình xe. Kết nối HUD, chọn Extend với một ứng dụng khác trên HUD.
2. Vào Hiển thị → Cài đặt. Bật VietMap Live khi Extend trên HUD. Bấm Nguồn VietMap.
3. Chọn Chỉ đọc trực tiếp. Mở Chẩn đoán VietMap sau 10 giây. Số yêu cầu chụp phải bằng 0. So sánh thông tin trên hai màn hình. Khi không có nhãn rõ, phần đó để trống. Đóng và mở lại hộp chẩn đoán để lấy số liệu mới.
4. Tự động là mặc định. Nếu không đọc được một bong bóng, ứng dụng chuyển sang ảnh cho toàn bộ các bong bóng. Chỉ dùng ảnh giữ cách hiển thị của 0.4, phù hợp khi cần biểu tượng hoặc nội dung chưa được hỗ trợ.
5. Thử tắt bong bóng, về Duplicate, bật lại Extend, rồi tháo HUD. Kiểm tra hình cũ biến mất. Nếu nhãn không nhận được, ghi lại kết quả Chẩn đoán VietMap và phiên bản VietMap Live để đối chiếu.

## Giới hạn

- Chế độ trực tiếp vẽ lại giới hạn tốc độ và khoảng cách camera từ nhãn rõ ràng hoặc ID tốc độ giới hạn được hỗ trợ. Không đọc được hình vẽ không có nhãn. Không suy đoán số đứng riêng, không tự phân tích hình ảnh. Không đảm bảo nhận đủ các biển báo, chỉ dẫn rẽ hoặc cảnh báo khác.
- Trợ năng nhận sự kiện và kiểm tra lại sau 1,5 giây khi đọc trực tiếp. Ảnh dự phòng tối đa 2 yêu cầu/giây. Nội dung bị xóa khi mất cửa sổ hoặc không có cập nhật hợp lệ sau khoảng 2,3 giây. Không phát hiện được trường hợp chính VietMap vẫn cung cấp nhãn cũ.
- Số lần chụp là số yêu cầu trong phiên hiện tại, đặt lại khi đổi nguồn hoặc khởi động lại lớp phủ. Chưa đo tải máy và độ trễ trên thiết bị thật.

## Nền tảng từ bản 0.4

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

# HUD Center 0.9 • Giờ hiện tại trong vòng tốc độ GPS

Cài cập nhật lên 0.8. Giờ hiển thị mặc định ở phía trên tốc độ theo dạng HH:mm (24 giờ). Mục Tốc độ → Hiện giờ trong vòng tốc độ (24 giờ) cho phép bật hoặc tắt và xem trước. Khi tắt, vòng tốc độ trở về bố cục 0.8.

Giờ lấy từ đồng hồ và múi giờ hệ thống của box. Nếu sai giờ, kiểm tra Ngày và giờ trên box. Đồng hồ cập nhật khi đổi phút, chỉnh giờ, đổi múi giờ và bật lại màn hình. Khi mất GPS, phần tốc độ hiện -- còn giờ vẫn hiển thị. Giờ đi cùng vòng tròn trên màn hình xe và HUD. Không cần thêm quyền.

Kiểm tra trên box khi xe đỗ bằng cách xem giờ qua một lần đổi phút, thử Duplicate và Extend rồi tắt và bật lại tùy chọn. Hình trong reports/ClockPreview.png là mô phỏng bố cục với phông Arial. Kích thước và độ nét thực tế phụ thuộc thiết bị.

# HUD Center 0.8 • Duplicate, Extend và Home trên xe

Cài cập nhật APK lên bản 0.7 có cùng chữ ký. Bật Trợ năng của HUD Center để nhận biết ứng dụng trên HUD và phản ứng với Home của hệ thống. Tính năng quan sát nhiều màn hình dùng Android 11 trở lên. Bản cũ vẫn nằm trong HudCenter_v0_7.

## Sử dụng

- **Duplicate** chuyển các ứng dụng HUD về xe, đưa ứng dụng trên cùng về cuối cùng để nó nổi lên trước. Khi phát hiện một cửa sổ vừa chuyển hoặc HUD Center vẫn che nó, ứng dụng thử đưa nó lên trước thêm một lần. Các lớp phủ GPS và nút nổi vẫn hoạt động theo cài đặt.
- **Extend** ưu tiên ứng dụng gần nhất trên HUD. Nếu ứng dụng đó đã bị gỡ, bị tắt hoặc lệnh mở thất bại thì thử ứng dụng dự phòng. Nếu cả hai không mở được, thao tác Extend thủ công hiện danh sách chọn. Nút Chọn app khác cho HUD luôn cho phép chọn trực tiếp.
- **Hiển thị → Ứng dụng dự phòng** đặt sẵn ứng dụng mà không chuyển màn hình. Lần nâng cấp đầu dùng ứng dụng HUD đã lưu từ 0.7 làm lựa chọn dự phòng ban đầu. Chọn Bỏ chọn nếu không muốn dùng dự phòng.
- **Home trên xe** có tại Trang chính khi Extend, trong Hiển thị và trong menu nhấn giữ nút nổi khi Extend. Nút này gửi lệnh Home đến màn hình xe. Với phím Home hệ thống, HUD Center dựa vào thay đổi cửa sổ do Android báo. Nếu trình khởi chạy thay ứng dụng HUD, phần mềm thử khôi phục một lần sau khi chuyển cảnh.
- Phần theo dõi chỉ xét tên gói ứng dụng, loại cửa sổ và màn hình. Không dùng ảnh hay đọc chữ để xác định ứng dụng. Cơ chế cắt biển VietMap riêng vẫn theo thiết lập 0.6 và 0.7.

## Kiểm tra khi xe đang đỗ

1. Chọn ứng dụng dự phòng khác Maps, rồi chọn Maps cho HUD. Khi Extend, mở ứng dụng khác trên xe và bấm Duplicate. Kiểm tra Maps nằm trước ứng dụng kia trên xe.
2. Bấm Extend từ nút nổi. Maps phải trở lại HUD. Chọn một ứng dụng HUD khác, lặp lại Duplicate và Extend, kiểm tra ứng dụng mới được nhớ.
3. Bấm phím Home hệ thống khi Extend. Kiểm tra launcher ở màn hình xe và ứng dụng đang chạy vẫn ở HUD. Thử thêm nút Home trên xe. Xem mục Hiển thị → Kết quả nếu firmware không làm đúng.
4. Thử chuyển nhanh giữa các chế độ. Kiểm tra không có lệnh cũ chạy sau khi đã về Duplicate hoặc tháo HUD.

## Giới hạn

Android Box quyết định ứng dụng được mở ở màn hình nào. Một số launcher ẩn danh sách cửa sổ, không báo Home hoặc ép đồng bộ hai màn hình. Nếu thiếu thông tin, HUD Center dùng ứng dụng đã ra lệnh mở gần nhất. Tùy ứng dụng, Android có thể tạo lại màn hình thay vì giữ nguyên nội dung. Không thể đảm bảo khôi phục đúng từng trang hoặc phiên phát. Chưa thử trên ApplePie Rocket và HUD thực tế.

## Hướng dẫn căn biển từ bản 0.6

1. Bật quyền Trợ năng và đặt bong bóng ngang của VietMap Live trọn trong màn hình xe.
2. Kết nối HUD, chọn Extend, bật VietMap Live khi Extend. Trong Hiển thị → Nguồn VietMap chọn Chỉ biển giới hạn tốc độ. Bản 0.6 tự chọn mục này khi nâng từ Tự động hoặc Ảnh. Nếu đang dùng Chỉ đọc trực tiếp, lựa chọn đó được giữ để tránh tự bật chụp ảnh.
3. Chọn Căn biển. Khung xem trước là phần ảnh sẽ đưa lên HUD. Mặc định tâm ở 83% chiều ngang, 50% chiều cao của bong bóng, đường kính 96% chiều cao. Căn sao cho thấy đủ cả viền đỏ và không lẫn số tốc độ GPS. Nếu chỉ thấy ! trên VietMap thì HUD cũng phải hiện !.
4. Kích thước trên HUD mặc định 125%, có thể chỉnh từ 50% đến 300%. Mục này thay đổi kích thước trên HUD, giữ nguyên vùng lấy ảnh. Bấm Lưu để giữ cài đặt, Hủy để quay lại hoặc Mặc định để căn lại.
5. Khi di chuyển bong bóng, vị trí biển trên HUD đi theo vị trí tương đối trên màn hình xe. Muốn xem cả thanh, chọn Ảnh toàn bong bóng.

## Phạm vi và kiểm tra

- Dùng ảnh thật, không nhận dạng ký tự hoặc suy đoán giá trị biển. API Trợ năng của Android 13 vẫn lấy khung hình màn hình chính. Chỉ phần tròn trong vùng đã căn được vẽ, không lưu ảnh ra tệp. Chế độ biển không duyệt cây nhãn VietMap. Tần suất yêu cầu chụp tối đa 2 lần/giây.
- Ứng dụng cần đúng một cửa sổ VietMap nằm trọn trong màn hình, có tỷ lệ ngang từ 1,55 đến 5 lần chiều cao. Nếu không đáp ứng, ứng dụng ẩn biển và báo trạng thái. Khi đó xem Chẩn đoán VietMap để biết kích thước cửa sổ.
- Vùng cắt dựa trên bố cục. Nếu VietMap thay đổi bố cục hoặc bị che, ảnh có thể sai. Đối chiếu trực tiếp với bong bóng thật, kiểm tra khi tắt bong bóng, đổi chế độ và kết nối lại HUD. Khi không nhận ảnh mới, ứng dụng ẩn ảnh cũ sau khoảng 2,3 giây.


# HUD Center 0.7 • Sửa lỗi GPS, màn hình và khởi động

Cài cập nhật HudCenter_v0_7.apk trên bản 0.6 cùng chữ ký. Không gỡ ứng dụng để giữ cài đặt. Bản 0.6 vẫn ở D:/Android APK/HudCenter_v0_6. Android có thể không cho phép hạ phiên bản trực tiếp.

## Thay đổi

- GPS tính tuổi dữ liệu theo thời điểm đo. Bỏ mẫu trùng, lùi thời gian, đến từ tương lai hoặc cũ từ 3,5 giây. Hiện -- khi hết hạn. Chỉ tính tốc độ từ quãng đường khi cả hai điểm có sai số tối đa 30 m, quãng dịch chuyển vượt ngưỡng nhiễu và thời gian đủ dài. Hạn chế bước nhảy tăng tốc bất thường khi GPS thiếu tốc độ. Không vẽ lại khi con số giữ nguyên.
- Duplicate lưu riêng từng ứng dụng chưa gửi được lệnh về màn hình xe. Nhấn lại Duplicate để thử lại. Android có thể chấp nhận lệnh nhưng firmware vẫn tự quyết định vị trí thực của cửa sổ.
- Extend ghi nhớ tên, loại và ID màn hình. Khi mất HUD, đưa lớp phủ về xe. Khi kết nối lại với ID mới, chỉ tự chọn nếu có một màn hình khớp. Nếu nhiều màn hình cùng tên hoặc đổi tên, chọn thủ công tại Hiển thị. Nếu đang Extend, về Duplicate trước khi đổi màn hình.
- Xử lý tín hiệu QUICKBOOT_POWERON khi hệ thống đã mở khóa, giữ kiểm tra quyền và chế độ an toàn. Bỏ qua tín hiệu trùng trong 90 giây của cùng phiên khởi động. Cập nhật ứng dụng không tự chạy quy trình kết nối. Phụ thuộc tín hiệu mà firmware phát.
- Xử lý trường hợp mất quyền Bluetooth, HUD bị rút lúc tạo lớp phủ và GPS không đăng ký được. Giới hạn độ dài nhật ký hiển thị. Giữ thiết lập Căn biển và cách vẽ biển của 0.6.

## Kiểm tra trên box khi xe đang đỗ

1. Kiểm tra Trợ năng, vòng tốc độ và phần Căn biển sau cập nhật. Nếu GPS mất tín hiệu, kiểm tra dấu -- rồi thử lại khi có tín hiệu.
2. Chọn Extend, mở hai ứng dụng lần lượt, về Duplicate. Nếu nút báo Thử lại, bấm để chuyển riêng ứng dụng còn lại.
3. Ngắt HUD khi còn màn hình phụ khác. Kiểm tra vòng tốc độ về màn hình xe và biển không chuyển nhầm. Nối lại HUD, đợi kết nối ổn định.
4. Thử khởi động bình thường và khởi động nhanh. Mở Nhật ký để kiểm tra chỉ có một lần yêu cầu kết nối trong mỗi lần bật máy.

Chưa xác minh trên ApplePie Rocket hoặc HUD vật lý. Kiểm thử tự động dùng dữ liệu mô phỏng và kiểm tra logic. Không dùng kết quả đó để kết luận độ chính xác thực địa hoặc mức tiết kiệm tài nguyên.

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


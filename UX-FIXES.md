# GreenSteps Mobile · Bản sửa sau rà soát UX

Đối chiếu với [bản rà soát](UX-REVIEW.md). Phạm vi thay đổi là ứng dụng Android.

## Ví, đơn hàng và thanh toán

- Ví dùng trường nhập theo nghiệp vụ, tách điểm và tiền, giữ số 0 đầu tài khoản, bỏ ngân hàng gán sẵn. Người dùng xem lại trước khi gửi. Nếu mất phản hồi, app hướng dẫn kiểm tra lịch sử và chặn thao tác lặp trong màn hình.
- Hủy đơn tập trung tại chi tiết và cần xác nhận. Đổi ngày và hoàn tiền tách riêng. Hiện trạng thái, lịch sử yêu cầu và giới hạn thao tác theo trạng thái đơn.
- Kiểm tra lại ưu đãi khi đổi ngày, phân biệt chờ xác nhận với thanh toán thành công và nêu rõ khi QR hết hạn. Tra cứu đơn yêu cầu đăng nhập theo API hiện có.

## Khám phá, cộng đồng và lịch trình

- Khách vào thẳng Khám phá. Giữ lưới hai cột, thêm lưu trên thẻ, đưa gợi ý AI xuống dưới sản phẩm. Tìm kiếm cho lọc theo loại và giá, giữ kết quả tải được khi một nguồn lỗi.
- Bảng tin có ảnh theo tỉ lệ, mở rộng nội dung, thẻ mời và bình luận nhanh. Trang chi tiết dành cho hội thoại đầy đủ.
- Tab trợ lý dùng chung một ô nhập cho gợi ý và trò chuyện. Có thể mở danh sách đã lưu rồi quay lại hội thoại. Trình sửa lịch trình có bộ chọn giờ và cho thử lưu lại khi lỗi. Bản đồ hướng dẫn chọn điểm và không tự vẽ tuyến giả.
- Đặt cọc lịch trình cần xác nhận rồi mở lịch trình trên web GreenSteps để tính khoản cọc theo đối tác. Android chỉ có tổng ước tính. Người dùng có thể phải đăng nhập lại trên web.

## Tài khoản và hỗ trợ

- Đưa đăng nhập lên đầu trang khách, ẩn chức năng cần tài khoản, cải thiện quay lại tác vụ sau đăng nhập và gửi lại mã. Tách đổi email và mật khẩu, xác nhận trước khi đăng xuất các thiết bị khác.
- Thông báo mở nội dung liên quan nếu có tham chiếu. Trợ giúp chia theo chủ đề.

## Kiểm chứng

- Bản debug và APK kiểm thử biên dịch thành công. 47/47 kiểm thử đơn vị đạt. [Android Lint](app/build/reports/lint-results-debug.html) ghi nhận 0 lỗi, 285 cảnh báo.
- Android Emulator đạt 8/8 bài. Sáu bài tương tác kiểm tra hủy đơn khi mất phản hồi, sửa thông tin ví trước khi gửi, chat và bình luận, yêu thích, tìm kiếm khi lỗi một nguồn và dừng đăng xuất thiết bị khác. Hai bài còn lại đo 56 bố cục ở 320dp sáng và 412dp tối với chữ 130%.
- Dùng API giả lập cho tương tác. Chưa kiểm tra giao dịch thật, tài khoản thật, đặt cọc trên web, TalkBack hoặc thiết bị vật lý. Đo bố cục tự động không đảm bảo mọi nội dung động đều vừa màn hình.

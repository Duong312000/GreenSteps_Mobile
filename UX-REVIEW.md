# GreenSteps Mobile · Rà soát trải nghiệm Android

Phạm vi gồm 27 Activity khai báo trong manifest và 55 tệp bố cục, kể cả thẻ, biểu mẫu và các tab. Một bố cục có thể phục vụ nhiều màn hình. Đối chiếu ảnh chụp máy ảo ở chế độ khách với mã nguồn. Chưa thao tác trên tài khoản thật, giao dịch hay dữ liệu của người dùng.

**Ảnh** là quan sát trên bản chạy. **Mã** là hành vi hoặc rủi ro suy ra từ triển khai Android. **Đề xuất** là thay đổi nên thử với người dùng. Đường dẫn Java tính từ app/src/main/java/com/greensteps/mobile/ui.

## P0 · Sửa trước khi cho người dùng giao dịch

| Nơi | Phát hiện | Điều kiện đạt |
|---|---|---|
| Ví · Mã | WalletActivity.java dòng 86–130 dùng chung một biểu mẫu cho sáu nghiệp vụ, kể cả liên kết ngân hàng. Tên ngân hàng gán sẵn Vietcombank. Lỗi đọc số có thể để lại giá trị 0. | Liên kết chỉ hỏi thông tin ngân hàng. Hiển thị đúng ngân hàng người dùng chọn hoặc công bố rõ nếu chỉ hỗ trợ một ngân hàng. Chặn số tiền hoặc điểm không hợp lệ. |
| Chuyển tiền và điểm · Mã | WalletActivity.java dòng 113, 213 đóng biểu mẫu trước phản hồi và bỏ trống xử lý lỗi kết nối. | Cho xem lại người nhận, số tiền và đơn vị. Chặn gửi lặp khi đang chờ. Khi mất kết nối sau khi gửi, hiển thị trạng thái chưa xác định và đường dẫn kiểm tra lịch sử. |
| Hủy và hoàn · Mã | BookingsFragment.java dòng 57 hỏi xác nhận. BookingDetailActivity.java dòng 42–43, 93–103 gọi API ngay. Lý do hoàn dùng chung ô với đổi lịch. | Cả hai nơi cùng yêu cầu xác nhận, nêu đúng mã đơn, điều kiện và hậu quả. Chọn quay lại không gửi yêu cầu. Chỉ cho thao tác phù hợp trạng thái đơn. |
| Kết quả thay đổi đơn · Mã | BookingDetailActivity.java dòng 66, 81, 122 bỏ trống khi mất mạng. Lịch sử đổi lịch chỉ hiện số lượng. | Phân biệt đang gửi, đã nhận yêu cầu, đã duyệt, từ chối và chưa rõ kết quả. Hiện ngày và trạng thái từng yêu cầu. Không báo thành công trước khi được xác nhận. |

## P1 · Giảm chỗ người dùng dễ mắc kẹt

| Luồng | Phát hiện | Cách sửa và kiểm tra |
|---|---|---|
| Mở app · Mã | SplashActivity chờ cố định 700 ms rồi đưa khách đến đăng nhập. | Bỏ thời gian chờ nhân tạo. Thử đưa khách thẳng đến Khám phá. Sau đăng nhập trả về đúng tác vụ đang làm. |
| Đăng nhập, đăng ký, quên mật khẩu · Ảnh và mã | Lựa chọn khám phá nằm sau nhiều nút. Quên mật khẩu có nhiều bước, đăng ký có gửi lại OTP. | Nhấn mạnh một hành động chính từng bước. Cho sửa email, gửi lại mã và giữ dữ liệu hợp lệ khi lỗi. |
| Tìm kiếm · Mã | GlobalSearchActivity tìm tour và dịch vụ khi gửi truy vấn. Màn kết quả thiếu công cụ lọc. | Giữ từ khóa khi quay lại. Phân biệt không có kết quả với một nguồn lỗi. Cho lọc giá và loại dịch vụ ngay ở kết quả. |
| Chi tiết tour, đánh giá · Ảnh và mã | Tiêu đề, mô tả và điểm số chiếm phần đầu. Ô đánh giá dùng dãy lựa chọn 5 đến 1. | Đưa thời lượng, giá theo đơn vị và chính sách gần nút đặt. Dùng năm sao có nhãn đọc được, không chọn điểm thay khách. |
| Đặt và thanh toán · Mã | BookingCheckoutActivity có giá chuyến đi, trả trước, còn lại, mã giảm và hai phương thức. | Trình bày rõ tổng, giảm, trả ngay và còn lại. Khi đổi ngày hoặc khách, kiểm tra nút đặt chỉ dùng báo giá mới. Phương thức bảo trì phải có lý do. |
| SePay và kết quả · Mã | Có màn web, kiểm tra trạng thái và các kết quả hết hạn hoặc chưa xác nhận. Có thông báo chứa IPN. | Dùng ngôn ngữ thông thường. Khi đã chuyển tiền nhưng chưa xác nhận, ưu tiên kiểm tra đơn cũ và hỗ trợ. Kiểm tra cả khi thoát app rồi mở lại. |
| Tra cứu đơn · Mã | BookingLookupActivity.java dòng 57, 75 bỏ qua đầu vào trống và chỉ bật lại nút khi lỗi mạng. Kết quả cũ có thể còn trên màn hình. | Báo lỗi ngay dưới ô nhập. Sau lần tìm thứ hai bị lỗi, không gán kết quả cũ cho truy vấn mới. |
| Đơn của tôi · Mã | Có nhiều đường quản lý đơn, gồm tab đơn xe riêng. | Cho tìm theo mã, trạng thái, loại dịch vụ. Nếu đơn xe tách riêng, chỉ rõ đường đi ngay trong danh sách chung. |
| Ẩm thực và xe · Mã | Hai luồng riêng có ngày, số người hoặc ghế. Thông báo lỗi đặt xe gợi ý đăng nhập cho cả trường hợp thất bại khác. | Nêu giờ, số người, đơn vị và giá trước khi xác nhận. Phân biệt hết chỗ, chưa đăng nhập, lỗi kết nối. Thành công có đường mở đơn. |
| Ưu đãi và mã đã lưu · Mã | PromotionsActivity nhận mã, VouchersActivity sao chép, thanh toán nhập mã. | Mở danh sách mã hợp lệ từ trang đặt, chọn một lần để áp dụng. Nêu rõ vì sao mã chưa đủ điều kiện. |
| Thông báo · Mã | NotificationsActivity.java dòng 59 chỉ đánh dấu đã đọc. Chạm thông báo đã đọc không làm gì. | Nếu có mã đối tượng, mở đúng đơn hoặc bài. Nếu thiếu đích, mở nội dung đầy đủ. |
| Bảo mật tài khoản · Mã | AccountSecurityActivity.java dòng 69 đăng xuất thiết bị khác ngay. Nhiều nhánh lỗi mạng bỏ trống. | Xác nhận phạm vi đăng xuất. Tách đổi mật khẩu, email, quản lý thiết bị. Báo lỗi tại thao tác và không xóa nội dung hợp lệ. |
| Cộng đồng · Ảnh và mã | Hashtag bị cắt, URL mời dài, ảnh cố định 246dp, văn bản tối đa 5 dòng. | Đưa hashtag vào khu khám phá chủ đề. Dùng thẻ mời, ảnh theo tỉ lệ và Xem thêm. Thử bài dọc, bài chỉ có chữ và ảnh ngang. |
| Chi tiết bài, đăng bài · Mã | Bình luận mở màn mới. Biểu mẫu dùng chung với thử thách. | Ưu tiên bình luận nhanh trên bảng tin. Giữ trang chi tiết cho liên kết trực tiếp. Khi đăng thất bại giữ ảnh và nội dung. |
| Trợ lý · Ảnh và mã | Hai màn hình có ô nhập, gợi ý và lời chào riêng. | Dùng một cuộc trò chuyện trong tab, đưa lịch trình đã lưu vào danh sách. Khi gửi câu đầu chỉ hiện một lời chào, không mất ngữ cảnh khi quay lại. |
| Lịch trình và bản đồ · Mã | ScheduleEditorActivity gom chỉnh sửa, bản đồ, cộng tác, chi phí và đặt cọc. Có chỗ nhập giờ HH:mm thủ công. | Mỗi chế độ một hành động chính. Dùng bộ chọn giờ. Chuyển giữa bản đồ và danh sách giữ ngày, điểm đang chọn và vị trí cuộn. |
| Bản đồ độc lập · Mã | InteractiveMapActivity yêu cầu ít nhất hai điểm để vẽ tuyến. | Chỉ dẫn chọn điểm tiếp theo trước khi nhấn, hiện số điểm đã chọn. Giữ lộ trình nếu tính đường lỗi. |

## P2 · Tinh giản và thống nhất

- **Khám phá · Ảnh** — Ảnh đầu trang lặp với điểm đến. Thẻ AI chứa Ví và Tra cứu. Thử đưa sản phẩm lên trước thẻ AI. Giữ tra cứu cho khách ở khu Chuyến đi. Đo số thao tác từ mở app đến xem giá.
- **Lưới và yêu thích · Ảnh** — Giữ hai cột. Tiêu đề đang bị cắt sau hai dòng và có ảnh chứa chữ quảng cáo. Ưu tiên tên ngắn phân biệt tour, ảnh nguyên bản và thao tác lưu ngay trên thẻ.
- **Cá nhân · Ảnh** — Tài khoản khách có dấu gạch ở ví, nút đăng nhập nằm cuối. Chuyển đăng nhập lên ảnh bìa, giảm lối tắt trùng với thanh điều hướng. Giữ lối vào bài viết của tôi.
- **Trợ giúp · Mã** — HelpCenterActivity gộp tiêu chuẩn, hủy đơn, quy tắc và liên hệ. Cho vào thẳng chủ đề cần giải quyết từ đơn hoặc báo cáo bài.
- **Toàn app · Đề xuất** — Chuẩn hóa đơn vị tiền, giờ địa phương, ngày, chữ hoa, lỗi bên dưới trường nhập. Vùng chạm tối thiểu 48dp. Ưu tiên nút có nhãn rõ và tránh dùng màu làm tín hiệu duy nhất.

## Kịch bản nghiệm thu

1. Dùng tài khoản thử nghiệm và API giả lập cho hủy đơn, hoàn tiền, chuyển ví. Kiểm tra nhấn hai lần, mất mạng giữa chừng và quay lại. Không tạo giao dịch thật.
2. Chạy từ khách sang đăng nhập khi lưu tour, bình luận và đặt. Kiểm tra còn đúng sản phẩm, ngày, số khách và bản nháp.
3. Thử màn hẹp 320dp, chữ lớn, giao diện tối, TalkBack và bàn phím mở. Kiểm tra thanh dưới không che nút, giá hay trường đang nhập.
4. So sánh hai bản bằng thời gian tìm tour, số lần quay lại, số lỗi phải nhập lại và khả năng giải thích số tiền trả ngay. Chưa có dữ liệu người dùng để kết luận trước.

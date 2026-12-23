# GreenSteps Mobile – tiến độ nghiệm thu

## 1. Độ ổn định và API

- Bốn API GET công khai trả về HTTP 200 tại lần kiểm tra. Danh mục có 32 tour, 146 dịch vụ. API điểm đến trả về đối tượng chứa items, bảng tin có 10 bài. Mẫu ảnh của tour và dịch vụ trả về image/jpeg. Chi tiết tour đầu tiên có 5 ảnh và dữ liệu hoạt động theo từng ngày.
- Tải tối đa 12 thẻ lúc đầu. Tìm kiếm tour và dịch vụ đồng thời, hủy yêu cầu cũ. Hiển thị dữ liệu đã tải khi gặp lỗi. Xử lý giá âm và truyền mô tả dài giữa các màn hình.
- Kiểm thử Retrofit kiểm tra khai báo các phương thức. Chưa xác minh toàn bộ điểm cuối bằng tài khoản thật.

## 2. Thiết kế

- Thống nhất màu, bán kính, chữ và bề mặt. Màn đăng nhập có ảnh bìa. Tour có ảnh chọn được và lịch trình theo ngày khi có dữ liệu. Bảng tin hiển thị thêm các ảnh trong bài.
- Hộ chiếu tính theo mã đơn tour hoàn thành. Không suy diễn địa danh hoặc lượng phát thải. Các dấu mở đơn tương ứng. Thẻ vé có mã đơn, ví tách tiền và điểm.
- Chờ xem ảnh chụp trực tiếp trên điện thoại để nghiệm thu hình thức.

## 3. Tương tác

- Vuốt ảnh, cuộn thu gọn tiêu đề tour, chạm tiêu đề để về đầu. Vuốt thẻ đơn để mở chi tiết, không hủy đơn. Hiệu ứng chờ danh mục, đếm điểm và phản hồi xác nhận.
- Debug APK biên dịch thành công và xác minh chữ ký v2. 54 kiểm thử đơn vị đạt, không bỏ qua bài nào. Lint debug ghi nhận 0 lỗi và 295 cảnh báo sau khi biên dịch PhoneJourneyTest.
- [Báo cáo kiểm thử](app/build/reports/tests/testDebugUnitTest/index.html) và [Lint](app/build/reports/lint-results-debug.html) được tạo lại khi chạy Gradle.

## 4. Redmi Note 13 Pro – chờ ADB qua USB

- Xác nhận đúng thiết bị vật lý, phiên bản Android và độ phân giải. Không xóa dữ liệu khi cập nhật ứng dụng.
- APK kiểm thử đã biên dịch. PhoneJourneyTest chỉ chạy khi truyền livePhone=true. Bài này mở màn hình khởi động, chọn tour đầu tiên, kiểm tra ảnh bìa đã giải mã và ảnh thứ hai thay thế ảnh đầu, thu gọn và mở lại ngày đầu tiên, dùng nút quay lại để về danh mục, chọn Hội An và soạn bản nháp 3 ngày. Dữ liệu mẫu cần có tour đầu tiên với nhiều ảnh và hoạt động. Bài không gửi yêu cầu cho AI và không tạo giao dịch.
- Kiểm tra thủ công ảnh thực sự hiển thị, cuộn và vuốt, Back, bàn phím, thay đổi tab khi đang tải, kết nối lại mạng, chạm liên tiếp, đăng nhập và mở lại ứng dụng. Kiểm tra các luồng có dữ liệu cá nhân bằng tài khoản thử nghiệm.
- Chụp màn hình không chứa thông tin cá nhân, đo thời gian khởi động và kiểm tra lỗi ứng dụng. Phân biệt kết quả dùng API thật với InteractionFlowTest dùng phản hồi kiểm thử nội bộ. Chưa chạy bài kiểm thử thiết bị cho bản này.

## 5. Phát hành – chưa bắt đầu

Chờ nghiệm thu trên điện thoại theo thứ tự đã thống nhất. APK debug không phải bản phát hành. Không dùng tệp AAB cũ chưa ký làm bản nộp.

# GreenSteps Mobile — Đối chiếu chức năng khách du lịch (27/12/2026)

## Mục tiêu
Bám chức năng khách du lịch trên web GreenSteps, không yêu cầu sao chép nguyên giao diện responsive. Không bao gồm quản trị viên hoặc nhà cung cấp; giữ bố cục thẻ sản phẩm ưu tiên của bản Android và ảnh / skeleton vuông 1:1.

## Đã triển khai
- Khám phá: ảnh thẻ sản phẩm và skeleton 1:1, giữ vị trí chữ, giá, nút và nền cũ.
- Google Maps: SDK Android ở khám phá, chi tiết và chỉnh lịch trình; vị trí thật, tìm kiếm/chỉ đường. Khóa cấu hình cục bộ ngoài Git.
- Tour và lịch trình: nút tự chỉnh sửa lịch, lưu bản nháp trên thiết bị không cần tài khoản; thêm/chọn ngày, di chuyển điểm, chi phí và ghi chú điểm, danh sách bản nháp; ngày đi/về, sổ tay/checklist cục bộ, kiểm tra giờ chồng. Màn xem tiền cọc native, phí dịch vụ đối tác và VAT theo quy tắc web, thay đổi số khách, sau đó đi vào luồng checkout thật.
- Lưu trú: chọn phòng/tiện nghi/sức chứa/chính sách và ngày nhận trả, báo giá thật từ backend, không cần đăng nhập khi chỉ xem.
- Giao thông: ảnh xe, điểm đón/trả theo dữ liệu, tính CO2e, báo giá/kiểm tra xe trống.
- Ẩm thực: lưu quán, chia sẻ, thêm vào bản nháp lịch trình.
- Ưu đãi: danh sách công khai, bộ lọc loại/danh mục/điểm đến, kho voucher tách riêng.
- Cộng đồng: tạo bài viết/câu hỏi/reel/bài kèm lịch trình, chọn nhiều ảnh, chọn video theo định dạng/kích thước, hashtag/vị trí, quyền sao chép/cộng tác; sửa nội dung/xóa bài của mình, hữu ích câu hỏi, xem video và chia sẻ.
- Đánh giá: lọc sao có sẵn, thêm sắp xếp, lượt thích, đọc/phản hồi bình luận theo API.
- Hồ sơ: ngày sinh, giới tính, địa chỉ, ảnh đại diện; sở thích du lịch lưu riêng trên máy. Thông báo: đánh dấu đã đọc, xóa riêng/tất cả có xác nhận.
- Trợ giúp: tìm kiếm/lọc chủ đề, đọc hướng dẫn trực tiếp trong app.

## Kiểm thử
Gradle offline testDebugUnitTest assembleDebug: 123/123 bài test, không lỗi; APK debug cài thành công. Đã mở bản mới trên emulator; kiểm tra khách không đăng nhập: trang khám phá, màn ưu đãi và bộ lọc, trang cá nhân/sở thích, trợ giúp. Trước đó đã kiểm tra thực tế Google Maps và chỉ đường, sửa/tự lưu lịch và mở lại, chọn phòng/báo giá thật, xem cọc native và đổi số người. Không tạo giao dịch/đặt chỗ/bài đăng/đánh giá thật, không upload ảnh cá nhân, không thay đổi tài khoản hay backend.

## Chưa xác nhận tương đương hoàn toàn
- Các thao tác cần tài khoản thật (thanh toán/QR/hủy/hoàn, đăng bài và upload media, cập nhật hồ sơ, thao tác thông báo/đánh giá) chưa kiểm thử end-to-end trên tài khoản thật. Không giả lập giao dịch thành công.
- Ghi chú từng chặng và đồng bộ sổ tay/checklist chỉ có dữ liệu local bên web, API chưa có trường tương ứng. Chưa bổ sung ghi chú riêng từng chặng.
- Cần đối chiếu thêm chia sẻ/cộng tác lịch trình từ trong editor, lưu địa điểm Google, AI theo từng ngày, ảnh bìa và lựa chọn chi phí chung từng hoạt động; thanh toán các chặng phương tiện; in/xuất xác nhận, thoát/mở lại QR, xác thực OTP khách; các tùy chọn bảo mật tài khoản sâu (passkey, thu hồi phiên, lịch sử bảo mật và email).
- Không coi các tính năng demo/static của web hoặc trang quản trị là nghiệp vụ khách du lịch.

APK kiểm thử: app/build/outputs/apk/debug/app-debug.apk. Không commit/push tự động.

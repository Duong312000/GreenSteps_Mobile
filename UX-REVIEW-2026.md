# GreenSteps Travel · Rà soát UI/UX 2026

[Logo gốc trên website](https://greensteps-livid.vercel.app/image/greensteps_logo_header.png) · [Bản tra cứu có bộ lọc](UX-REVIEW-2026.html)

**Cách đọc điểm** — Điểm UX trên 10 phản ánh thiết kế trước đợt chỉnh sửa này, dựa vào mã nguồn và ảnh bạn đã gửi. Mỗi mục được cân nhắc theo độ rõ của hành động, số bước, phản hồi khi chờ hoặc gặp lỗi, nhận diện và khả năng đọc. Điểm 3–4 cho thấy nguy cơ hiểu sai hoặc thao tác sai, 5–6 còn vướng, 7–8 khá rõ. Đây là đánh giá thiết kế, chưa đo trên máy thật.

**Phạm vi** — 28 Activity và 5 Fragment được chấm riêng, bao gồm cả màn chứa và phần nội dung. 24 nhóm bên dưới phân tích 394 tình huống, có thể cùng thuộc một màn. Danh mục bao phủ 56 tệp bố cục. Với màn của Android, trình duyệt và ứng dụng ngoài, chỉ đánh giá bước vào, quay lại và phản hồi do GreenSteps kiểm soát.

**Đã chỉnh trong mã · nhận diện** — Đưa logo mặt trời và đồi xanh từ website vào biểu tượng ứng dụng, cửa sổ mở và các vị trí thương hiệu. Bỏ lượt dựng màn chào thứ hai. Đồng bộ màu sáng và tối cùng chữ Be Vietnam Pro.

**Đã chỉnh trong mã · thao tác** — Tách tìm trong lưới hai cột khỏi tìm toàn bộ. Cho quay về chỉnh yêu cầu trong cuộc trò chuyện AI. Bổ sung phản hồi tải và thử lại ở ẩm thực, ưu đãi, kho mã và di chuyển. Phân biệt lịch trình đang tải với danh sách rỗng.

**Đã chỉnh trong mã · tránh nhầm** — QR giữ cảnh báo khi chưa xác minh được giao dịch và chặn yêu cầu kiểm tra chồng nhau. Bản đồ cho chọn điểm xuất phát và thứ tự 2–5 điểm. Chi tiết dịch vụ ghi rõ khi vị trí chỉ đại diện cho khu vực.

**Ưu tiên tiếp theo** — Giữ bản nháp và vị trí cuộn khi quay lại. Làm rõ tổng tiền trước xác nhận. Tách trình soạn bài khỏi bảng tin phụ và cho xem trước ảnh. Những hướng xử lý trong bảng vẫn là đề xuất trừ phần đã ghi nhận ở trên.

**Hướng hình ảnh và chuyển động** — Để ảnh thật dẫn dắt trang Khám phá. Giữ tỷ lệ ảnh nhất quán trong lưới, tên tối đa hai dòng và giá cùng hàng ngang giữa hai thẻ. Bảng tin dùng ảnh rộng, tác giả và thời gian ở trên, tương tác ngay dưới ảnh. Trợ lý mở bằng một ô nhập duy nhất. Khi tải, giữ hình khối đúng vị trí nội dung. Khi có dữ liệu, hiện dần trong 160–220 ms. Giảm chuyển động theo cài đặt hệ thống.

**Các nhánh cần phân biệt** — AiChatActivity có bộ soạn nhúng trong Trợ lý. Bản độc lập chưa thấy đường mở trực tiếp. CommunityActivity chủ yếu mở để soạn bài. MyBookingsActivity chứa BookingsFragment. Yêu thích và Kho mã dùng chung activity_simple_list. activity_splash đã ngừng dựng. item_simple_row và item_destination_card chưa thấy trong luồng chính.

## Tổng quan 33 màn và phần nội dung



| Hiển thị | Điểm | Thành phần | Hướng xử lý |
|---|---|---|---|
| Khởi động | 4 | SplashActivity | Một cửa sổ có logo thật, vào thẳng nội dung. |
| Khung ứng dụng | 7 | MainActivity | Giữ lịch sử riêng của từng tab và trạng thái ngoại tuyến. |
| Khám phá | 6 | HomeFragment | Tìm tại chỗ, tách rõ lối đi toàn bộ. |
| Tìm toàn bộ | 7 | GlobalSearchActivity | Phân biệt hai nguồn trả kết quả hay lỗi. |
| Chi tiết trải nghiệm | 7 | ServiceDetailActivity | Ưu tiên ảnh, ngày, giá, nguồn tọa độ. |
| Đăng nhập và đăng ký | 7 | AuthActivity | Mỗi bước một hành động chính. |
| Khôi phục tài khoản | 6 | ForgotPasswordActivity | Báo tiến độ và địa chỉ nhận OTP. |
| Đặt chỗ | 7 | BookingCheckoutActivity | Tách trả ngay, còn lại và ưu đãi. |
| QR ngân hàng | 5 | SepayPaymentActivity | Tách mã, chờ và chưa rõ giao dịch. |
| Kết quả thanh toán | 7 | BookingResultActivity | Nêu trạng thái có căn cứ, mở đúng đơn. |
| Trang chuyến đi | 7 | MyBookingsActivity | Tiêu đề và vé xe phải có lối vào rõ. |
| Danh sách vé | 7 | BookingsFragment | Giữ dữ liệu cũ khi làm mới, gỡ bộ lọc nhanh. |
| Tra cứu đơn | 6 | BookingLookupActivity | Nói rõ chỉ tra cứu tài khoản đang sử dụng. |
| Quản lý đơn | 6 | BookingDetailActivity | Ưu tiên vé và trạng thái, thu gọn đề nghị thay đổi. |
| Di chuyển | 6 | TransportActivity | Phản hồi theo từng tab và cách khôi phục. |
| Đặt xe | 6 | TransportDetailActivity | Làm rõ đơn vị thuê và giá theo ghế. |
| Khám phá ẩm thực | 6 | LocalFoodActivity | Phân biệt không có quán và mất kết nối. |
| Đặt bàn | 6 | FoodDetailActivity | Cho chọn giờ hợp lệ và giữ yêu cầu cũ. |
| Bản đồ | 4 | InteractiveMapActivity | Chọn điểm đầu và thứ tự các ghim. |
| Bảng tin | 7 | CommunityFragment | Giữ ảnh tràn ngang và hành động theo bài. |
| Đăng bài và bảng tin phụ | 5 | CommunityActivity | Một bộ soạn, một nền bảng tin. |
| Chi tiết bài | 6 | CommunityPostDetailActivity | Đọc theo luồng, giữ hội thoại và ảnh. |
| Trợ lý và lịch đã lưu | 6 | ItineraryFragment | Đổi giữa chat và kế hoạch mà không mất bản nháp. |
| Bộ soạn AI, cả bản độc lập | 6 | AiChatActivity | Mở lại cấu hình sau câu đầu, không đóng lịch sử. |
| Chỉnh hành trình | 5 | ScheduleEditorActivity | Tách tác vụ danh sách, bản đồ và cộng tác. |
| Cá nhân | 7 | ProfileFragment | Đơn cần xử lý trước, thành tích có dữ liệu. |
| Ví xanh | 6 | WalletActivity | Tách tiền và điểm, đối soát khi mất mạng. |
| Yêu thích | 7 | FavoritesActivity | Tải tăng dần và bỏ lưu có thể hoàn tác. |
| Kho mã | 6 | VouchersActivity | Phân biệt sao chép với áp dụng khi đặt. |
| Ưu đãi | 6 | PromotionsActivity | Tránh nhập nhằng mã đã lưu với chiến dịch. |
| Hộp thư | 7 | NotificationsActivity | Mở đúng đối tượng và đồng bộ trạng thái đọc. |
| Bảo mật | 6 | AccountSecurityActivity | Chia tác vụ, chỉ báo phiên hiện tại. |
| Trợ giúp | 6 | HelpCenterActivity | Mỗi chủ đề một lối giải quyết cụ thể. |

## 1. Vào ứng dụng

Mã nguồn · SplashActivity, MainActivity  
Bố cục · activity_splash, activity_main

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Biểu tượng ngoài màn hình chính | 4 | Lá đơn sắc dễ nhầm với ứng dụng môi trường khác | Dùng huy hiệu gốc có vùng an toàn bên trong mặt nạ Android. |
| Mở lạnh · màn hệ thống | 5 | Chưa có nền mở ứng dụng riêng, biểu tượng lệch website | Hiện huy hiệu trên nền mint, cùng tâm và cùng nền khi chuyển sang nội dung. |
| Khung chào sau hệ thống | 4 | Layout chào được dựng rồi chuyển ngay sang Main, có thể chớp hai lần | Chỉ giữ một lần nhận diện ở cửa sổ khởi động, bỏ khung chào trung gian. |
| Mở lại ứng dụng | 7 | Người quay lại cần thấy đúng việc đang làm | Nếu tiến trình bị thu hồi, khôi phục tab, truy vấn, vị trí cuộn và bản nháp. |
| Thanh điều hướng bốn tab | 8 | Tab được giữ nhưng khó quay lên đầu danh sách dài | Chạm lại tab đang chọn để về đầu, giữ vị trí khi đổi tab. |
| Ngoại tuyến toàn ứng dụng | 6 | Một biểu ngữ dùng chung chưa cho biết dữ liệu nào cũ | Giữ thông báo mảnh, ghi lần cập nhật của nội dung đang xem. |
| Có mạng trở lại | 6 | Biểu ngữ biến mất chưa chắc dữ liệu đã mới | Làm mới phần đọc bị lỗi, giữ dữ liệu nhập, không tự gửi lại giao dịch. |
| Xin quyền thông báo Android | 5 | Xin ngay khi đã đăng nhập có thể thiếu ngữ cảnh | Giới thiệu khi người dùng muốn nhận trạng thái đơn, cho phép bỏ qua. |
| Thông báo ngoài ứng dụng | 6 | Tiêu đề giao dịch cần kín đáo trên màn khóa | Dùng icon trạng thái đơn sắc, ẩn số tiền nhạy cảm và mở đúng đơn. |

## 2. Tài khoản và xác thực

Mã nguồn · AuthActivity, ForgotPasswordActivity  
Bố cục · activity_auth, activity_forgot_password

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Đăng nhập | 7 | Ảnh và nhiều lối ra cùng cạnh tranh với nút chính | Logo web gọn, nhãn trường cố định, gom lối phụ dưới nút đăng nhập. |
| Đăng nhập từ tác vụ bị chặn | 6 | Lý do đăng nhập rõ nhất ở tra cứu đơn | Nêu tác vụ nguồn và quay lại đúng thẻ hay bản nháp đã mở. |
| Tiếp tục với tư cách khách | 7 | Khách có thể không rõ dữ liệu sẽ được giữ | Dùng một lối trở lại khám phá, ghi tính năng cần tài khoản tại chỗ. |
| Đăng ký | 7 | Độ dài mật khẩu dễ chỉ được biết sau khi gửi | Hiện điều kiện khi nhập, kiểm tra email tại trường và giữ tên. |
| Xác thực đăng ký bằng OTP | 6 | Có nhiều nút đổi chế độ cạnh mã | Hiện email nhận mã đã che, dán cả mã, sửa email riêng. |
| Gửi lại OTP đăng ký | 5 | Thông báo chờ giây lát không có mốc rõ | Đếm ngược theo thời gian máy chủ, mở nút khi đủ điều kiện. |
| Đang gửi thông tin xác thực | 6 | Vòng xoay và nút dễ báo cùng một việc | Một nút bận có nhãn theo bước, khóa gửi lặp. |
| Lỗi thông tin đăng nhập hoặc đăng ký | 6 | Thông báo chung tách khỏi trường gây lỗi | Đặt lỗi cạnh trường và chuyển tiêu điểm vào chỗ cần sửa. |
| Lỗi ngoại tuyến khi xác thực | 6 | Thông báo kỹ thuật chưa cho đường tiếp tục | Giữ biểu mẫu, cho thử lại khi có mạng và quay lại dạng khách. |
| Quên mật khẩu · email | 7 | Phải nhớ email đã nhập từ màn trước | Điền sẵn địa chỉ hợp lệ, cho sửa và giải thích bước tiếp theo. |
| Quên mật khẩu · xác minh mã | 6 | Đổi địa chỉ và gửi lại chưa phân biệt rõ | Tách sửa email, nhận mã mới, thông báo mã cũ hết hiệu lực. |
| Quên mật khẩu · đặt mật khẩu | 7 | Chưa nhìn thấy rõ mình ở bước cuối | Hiện bước 3/3, cho xem mật khẩu và quy tắc. |
| Khôi phục · mã sai hoặc hết hạn | 5 | Hai nguyên nhân có hướng xử lý khác nhau | Cho nhập lại ngay và đặt hành động gửi mã mới cạnh lỗi. |
| Khôi phục · chờ và hoàn tất | 6 | Thông báo thành công ngắn dễ bị bỏ qua | Giữ trạng thái gửi, sau thành công về đăng nhập với email đã điền. |

## 3. Khám phá

Mã nguồn · HomeFragment, CatalogAdapter, DestinationCarouselAdapter  
Bố cục · fragment_home, item_catalog, view_catalog_placeholder, item_destination_card

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Trang đầu · bìa điểm đến | 7 | Biểu tượng tự vẽ, tiêu đề và ảnh có thể mất đồng bộ khi vuốt | Khóa nhận diện GreenSteps Travel theo web, chuyển chữ cùng ảnh. |
| Vuốt bìa hoặc chọn điểm | 6 | Tự đổi sau 5 giây có thể giành lựa chọn | Dừng khi chạm hoặc đang nhập, nêu rõ nơi nút mũi tên sẽ mở. |
| Ô tìm ngay trên trang | 5 | Gõ lọc tại chỗ nhưng Enter đổi sang trang khác | Enter cuộn đến lưới đang lọc, tìm rộng có nút độc lập. |
| Xóa từ khóa | 6 | Nút mũi tên và nút xóa đổi vai trò | Chỉ hiện dấu x khi có chữ, giữ loại và khoảng giá. |
| Tour xanh | 8 | Lưới hai cột giúp so sánh nhưng giá nằm dưới tên dài | Giữ hai cột, đồng hàng giá, phân biệt giá từ và giá mỗi khách. |
| Lưu trú | 6 | Thẻ dùng cùng cách ghi giá với tour | Ghi theo đêm hoặc đơn vị nguồn cung cấp, không suy đoán. |
| Dịch vụ | 6 | Danh sách dài trộn nhiều dịch vụ | Giữ nhóm đang chọn, hiển thị tên loại bằng tiếng Việt. |
| Lối tắt xe, quán, ưu đãi và bản đồ | 5 | Cùng dáng với chip lọc nhưng lại chuyển trang | Tách nhóm bằng đường phân cách và biểu tượng điều hướng. |
| Chọn điểm đến | 6 | Danh sách dài khó quét, có nơi chưa có sản phẩm | Tìm không dấu trong bảng chọn, hiển thị số kết quả theo loại. |
| Chọn mức giá | 7 | Mốc tiền rõ nhưng thiếu số kết quả trước khi áp dụng | Hiện số lượng từng khoảng, giữ lựa chọn khi đổi sắp xếp. |
| Sắp xếp | 7 | Tùy chọn mặc định khó hiểu, nhãn dài | Ghi tiêu chí đang dùng, đẩy giá chưa biết xuống cuối. |
| Lọc kết hợp | 6 | Tên địa điểm thay tiêu đề loại, khó biết phạm vi | Tóm tắt loại, giá và nơi đã chọn bằng nhãn gỡ riêng. |
| Lần tải đầu danh mục | 7 | Hai thẻ chờ có thể lệch chiều cao thẻ thật | Giữ khung đúng tỉ lệ ảnh và hai dòng tên, dừng chuyển động khi rời tab. |
| Đổi loại đang tải | 5 | Số lượng cũ có thể còn ở tiêu đề | Xóa số cũ trong lúc chờ, giữ bộ lọc luôn thấy được. |
| Kéo làm mới | 7 | Khó phân biệt dữ liệu vừa tải và bản lưu | Giữ thẻ hiện tại, một chỉ báo tiến trình, thông báo nếu dùng bản lưu. |
| Ngoại tuyến có bản lưu | 7 | Thông báo ngắn biến mất nhưng giá có thể cũ | Gắn nhãn bản lưu và thời gian đến khi tải lại thành công. |
| Lỗi không có bản lưu | 6 | Trang trống giống không tìm thấy | Nêu lỗi kết nối và một nút thử lại, không hiển thị số 0 giả. |
| Danh mục không có dữ liệu | 5 | Thử lại không giúp khi danh mục thực sự rỗng | Cho đổi loại hoặc chọn địa điểm khác. |
| Không khớp từ khóa hoặc giá | 6 | Hướng mở rộng có thể làm mất bộ lọc | Ưu tiên bỏ đúng điều kiện đang loại hết kết quả. |
| Xem thêm danh mục | 7 | Tải từng 12 mục nhưng chưa có lối về đầu nhanh | Giữ vị trí thẻ cũ khi thêm, cho về đầu ở lần chạm lại tab. |
| Thẻ tour và dịch vụ | 7 | Huy hiệu, tim và sao tranh nhau diện tích ảnh | Một huy hiệu có căn cứ, đưa sao xuống hàng thông tin, dùng ảnh đúng nơi. |
| Ảnh thẻ lỗi | 4 | Biểu tượng lá thay ảnh khiến thẻ như sản phẩm của hãng | Dùng khung ảnh trung tính và nhãn thiếu ảnh, giữ nguyên chiều cao. |
| Lưu hoặc bỏ lưu từ lưới | 7 | Tim khách chuyển đăng nhập, có thể phải chạm lại | Giữ mục đang thao tác và phản hồi tại tim sau khi máy chủ xác nhận. |
| Lập lịch từ địa điểm | 8 | Chuyển được tên nhưng chưa mang theo giá | Chuyển khoảng giá nếu người dùng xác nhận, không tự gửi. |
| Thẻ AI cuối danh sách | 5 | Lặp với tab trợ lý và nút theo điểm đến | Bỏ lời quảng bá cuối trang, chỉ gợi ý khi có địa điểm hoặc không có kết quả. |
| Thẻ điểm đến cũ | 5 | Adapter còn trong nguồn dù trang chủ đã bỏ dãy ảnh | Giữ ngoài luồng chính để tránh lặp bìa, dọn khi không còn tham chiếu. |

## 4. Tìm toàn bộ

Mã nguồn · GlobalSearchActivity, CatalogAdapter  
Bố cục · activity_global_search, item_catalog

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Mở tìm kiếm chưa nhập | 5 | Chưa có kết quả dễ bị hiểu là đã tìm thất bại | Đặt tiêu điểm và gợi ý ví dụ, chỉ hiện rỗng sau một lần gửi. |
| Kết quả tour và dịch vụ | 7 | Hai nguồn về lệch thời điểm, thứ tự dễ đổi | Giữ kết quả đầu ổn định và gắn nhãn loại. |
| Lọc loại kết quả | 7 | Thiếu số lượng theo nhóm | Hiện số tour và dịch vụ, khóa tùy chọn chưa có dữ liệu. |
| Lọc giá toàn bộ | 7 | Cùng mốc giá với trang đầu nhưng trạng thái không truyền sang | Cho biết phạm vi mới và cho khôi phục lựa chọn. |
| Chờ hai nguồn | 6 | Vòng xoay giữa lưới có thể che dữ liệu đã về | Đưa tiến trình lên sát ô tìm và nêu nguồn còn chờ. |
| Lỗi một nguồn | 8 | Có cảnh báo nhưng chưa chỉ ra nguồn thất bại | Chỉ thử lại nguồn thiếu và giữ danh sách còn lại. |
| Lỗi cả hai nguồn | 5 | Nhãn có thể chưa đầy đủ quá nhẹ khi không tải được gì | Dùng thông báo lỗi toàn phần và một hành động thử lại. |
| Không khớp bộ lọc | 6 | Không có nút bỏ lọc ngay ở giữa trang | Cho xóa lọc mà không xóa từ khóa. |
| Không thấy từ khóa | 6 | Tên được lặp lại nhưng chưa có đường thoát | Đề nghị địa danh ngắn hơn và cho sửa trực tiếp. |

## 5. Chi tiết và đánh giá

Mã nguồn · ServiceDetailActivity, PhotoViewer  
Bố cục · activity_service_detail, bottom_sheet_review

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Chi tiết tour | 8 | Thông tin phong phú nhưng giá và đơn vị có thể cách xa nhau | Giữ giá, đơn vị và Đặt ngay trên cùng thanh đáy. |
| Chi tiết dịch vụ | 6 | Kế thừa khung tour với nội dung khác | Đặt loại, thời gian phục vụ và đơn vị giá trước mô tả. |
| Tải chi tiết bằng dữ liệu thẻ | 7 | Người đọc chưa biết mô tả nào đang được bổ sung | Giữ ảnh và tên có sẵn, chỉ dùng khung chờ nơi thiếu. |
| Chi tiết không tải đủ | 6 | Thông báo thử lại có thể trôi mất | Đặt thử lại ở mục thiếu, giữ dữ liệu thẻ. |
| Tạm ngừng đặt | 7 | Nút bị khóa chưa giải thích lý do | Giữ trạng thái, cho lưu hoặc tìm trải nghiệm tương tự. |
| Thư viện ảnh và ảnh thu nhỏ | 8 | Đổi ảnh qua vuốt hoặc nhấn nhưng ảnh đang chọn chủ yếu khác độ sáng | Thêm viền và số thứ tự, giữ vị trí khi quay lại. |
| Ảnh toàn màn hình và phóng to | 7 | Đóng bằng chữ trên ảnh tương phản biến đổi | Nút nền đặc, vuốt xuống để đóng khi chưa zoom, trả đúng ảnh nguồn. |
| Ảnh tour tải lỗi | 5 | Ảnh trống cùng kích thước ảnh tốt, chưa có cách khôi phục | Đặt thử lại tại ảnh, cho xem tiếp ảnh khác. |
| Tiêu đề rút gọn khi cuộn | 7 | Điểm chuyển có thể tạo hai nút quay lại | Chuyển độ mờ cùng chiều cuộn, chỉ một nút nhận chạm. |
| Mô tả mở rộng | 8 | Sáu dòng tiện đọc nhưng thu gọn có thể làm nhảy vị trí | Neo đầu mô tả, thu gọn xong vẫn thấy mục tiếp. |
| Lịch trình từng ngày | 8 | Có ngày, giờ, hoạt động, dấu cộng nhỏ | Toàn hàng mở được, giữ ngày đang đọc và báo mở hay đóng. |
| Thiếu lịch trình hoặc điểm xanh | 6 | Ẩn khi thiếu dữ liệu có thể bị hiểu là không cung cấp | Chỉ ghi thông tin có nguồn, giải thích dữ liệu chưa có khi ảnh hưởng quyết định. |
| Bản đồ khu vực | 4 | Ghim trung tâm thành phố đang mang tên tour như vị trí chính xác | Đổi cả tiêu đề lẫn ghim thành khu vực tham khảo, không gọi là điểm hẹn. |
| Hủy và hoàn tiền | 6 | Quy định chung có thể khác điều kiện đơn | Ưu tiên điều kiện của chính tour, dẫn sang hỗ trợ. |
| Đang tải nhận xét | 5 | Chưa tách phần tổng quan khỏi phần chờ đánh giá | Giữ tiêu đề, khung chờ từng nhận xét và số lượng nếu có. |
| Danh sách nhận xét | 6 | Khối văn bản khó chọn đúng đánh giá cần báo cáo | Chia theo tác giả, ngày và sao, menu theo dòng. |
| Chưa có nhận xét | 7 | Lời mời phù hợp nhưng chưa rõ ai có thể viết | Giải thích điều kiện viết và mở thẳng biểu mẫu. |
| Nhận xét không tải được | 5 | Thông báo không kèm cách tải lại khu vực | Đặt nút thử lại riêng, giữ phần mô tả. |
| Viết đánh giá | 7 | Chấm sao và bình luận dễ bỏ sót một bước | Hiện ý nghĩa số sao, giữ bản nháp khi thất bại. |
| Gửi đánh giá hoặc bị từ chối | 6 | Khó biết nhận xét đã lên chưa | Khóa nút khi gửi, cập nhật đúng nhận xét rồi mới đóng. |
| Chọn đánh giá để báo cáo | 5 | Danh sách rút gọn làm mất ngữ cảnh | Đặt báo cáo tại nhận xét và trích đúng nội dung. |
| Xác nhận báo cáo spam | 6 | Chỉ có lý do spam | Hiện lý do được hỗ trợ và thông báo tiếp nhận riêng. |

## 6. Đặt chỗ

Mã nguồn · BookingCheckoutActivity, VouchersActivity  
Bố cục · activity_booking_checkout, activity_simple_list, item_coupon_card

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Thông tin trước khi đặt | 7 | Ngày mặc định sau hai ngày dễ bị bỏ qua | Đánh dấu ngày gợi ý, cho xác nhận ngày và số khách rõ ràng. |
| Lịch chọn ngày | 7 | Giá có thể đổi theo ngày | Ghi ngày đã chọn ở phần tổng, báo mã cần áp lại. |
| Tăng giảm số khách | 7 | Giới hạn 20 có thể khác sức chứa thật | Bám sức chứa còn lại, nêu lý do khi không thể tăng. |
| Đang tính báo giá | 6 | Giá ước tính vẫn có thể được hiểu là giá chốt | Nhãn đang cập nhật và giữ chiều cao của số tiền. |
| Lỗi báo giá | 7 | Nút tải lại rõ, thiếu lý do vì sao chưa đặt được | Giữ ngày, người, mã và lỗi ngay trước nút. |
| Nhập mã giảm giá | 6 | Gõ mã xong vẫn cần nhấn áp dụng | Hiện trạng thái chưa áp dụng ngay cạnh mã và hỗ trợ phím Enter. |
| Chọn mã trong kho | 7 | Nút áp dụng chưa nói điều kiện | Xếp mã đủ điều kiện trước và hiển thị số giảm dự kiến. |
| Đang kiểm tra mã | 6 | Thay đổi ngày làm mất kết quả chưa có giải thích | Hủy kiểm tra cũ và nêu rõ cần tính lại. |
| Mã được áp dụng | 7 | Tạm giảm chưa phải số tiền được bảo đảm | Đặt dòng giảm ngay cạnh tổng và điều kiện ngắn. |
| Mã sai hoặc không đủ điều kiện | 6 | Lỗi chung khó phân biệt sai mã với hết hạn | Giữ mã để sửa, có nút bỏ mã và chọn khác. |
| Thanh toán bằng ví | 6 | Không thấy số dư cạnh lựa chọn | Nêu số dư khả dụng và phần còn thiếu nếu máy chủ cung cấp. |
| Thanh toán QR | 7 | Từ SePay chưa cho biết bước tiếp | Mô tả sẽ mở mã chuyển khoản, ghi thời hạn nếu có. |
| SePay đang tải, bảo trì hoặc lỗi | 6 | Phương thức bị khóa có thể trông như chưa chọn | Nêu rõ lý do, cho kiểm tra lại, không tự chuyển sang ví. |
| Đơn có cọc | 7 | Tổng, trả trước, còn lại và ưu đãi dễ bị đọc lẫn | Làm nổi bật trả ngay, hai dòng phụ cho tổng và còn lại. |
| Xem lại trước khi đặt | 8 | Đã có tóm tắt, CTA chưa ghi số tiền | Nêu phương thức cùng số tiền trả ngay, giữ sửa đơn. |
| Đang tạo đơn | 7 | Nút chờ tốt nhưng rời trang có thể gây lo lắng | Khóa gửi lặp và hướng dẫn nơi theo dõi nếu thoát. |
| Từ chối tạo đơn | 6 | Lỗi chung khó sửa đúng trường | Đưa lỗi về trường liên quan, cho báo giá lại. |
| Mất phản hồi sau khi đặt | 8 | Đã khóa đặt lại, chưa truy ra đơn cụ thể | Dẫn đến đơn phù hợp nhất, không gợi ý tạo đơn mới. |

## 7. QR và kết quả

Mã nguồn · SepayPaymentActivity, BookingResultActivity  
Bố cục · activity_sepay_payment, activity_booking_result

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Khởi tạo phiên QR | 6 | WebView có khoảng chờ trước khi mã xuất hiện | Hiện trạng thái mở mã, số đơn và nút quay lại an toàn. |
| QR trong trang thanh toán | 6 | Vùng web và nút kiểm tra cùng tranh sự chú ý | Ưu tiên mã, số tiền, nội dung và thời hạn. Giữ kiểm tra ở đáy. |
| Lỗi khởi tạo QR | 5 | Đang kiểm tra đơn dễ bị hiểu là giao dịch đã gửi | Tách tạo mã thất bại khỏi trạng thái đã thanh toán. |
| Chờ ngân hàng | 5 | Yêu cầu tự động và thủ công dễ trùng nhau | Gộp lần kiểm tra, nhắc chuyển một lần và cập nhật sau phản hồi. |
| Kiểm tra thủ công | 5 | Bấm liên tục trước khi có kết quả | Khóa tạm nút và báo lần cập nhật gần nhất. |
| Mất mạng lúc thanh toán | 3 | Lỗi lần hỏi trạng thái bị bỏ qua, có thể dẫn đến chuyển lại | Hiện cảnh báo bền, nhắc không chuyển hai lần và cho kiểm tra lại. |
| Trở lại đơn thanh toán dở | 6 | Từ hồ sơ mở lại có thể quên đơn nào | Hiện mã, tiền và trạng thái trước khi mở lại. |
| Đang xác minh kết quả | 6 | Thiếu mã đơn và đang xử lý trông tương tự | Khi thiếu mã, chuyển thẳng đến danh sách tra cứu. |
| Thành công đã xác nhận | 8 | Nhãn máy chủ thiên kỹ thuật | Dùng một dấu xác nhận, số tiền, tên tour và lối xem vé. |
| Hết hạn QR | 7 | Cần phân biệt đã chuyển và chưa chuyển | Ưu tiên kiểm tra đơn cũ nếu đã chuyển, không tự tạo mã mới. |
| Chưa được xác nhận hoặc thất bại | 5 | Thông báo chung bao nhiều nguyên nhân | Phân biệt từ chối với chưa rõ, chỉ đề nghị trả lại khi trạng thái cho phép. |
| Lỗi đồng bộ kết quả | 6 | Kiểm tra lại phải suy đoán | Giữ mã đơn, nút thử lại và lối về đơn hàng. |

## 8. Chuyến đi và tra cứu

Mã nguồn · MyBookingsActivity, BookingsFragment, BookingAdapter, BookingLookupActivity, BookingDetailActivity  
Bố cục · activity_my_bookings, fragment_bookings, item_booking, activity_booking_lookup, activity_booking_detail

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Danh sách đơn | 7 | Vé có mã nhưng thiếu thứ bậc ngày và trạng thái | Ngày đi trước mã, màu kèm nhãn, thao tác chính sát đáy. |
| Đang tải hoặc làm mới đơn | 6 | Xóa danh sách cũ khiến màn hình chớp | Giữ vé đã có và cập nhật tại chỗ. |
| Khách vào đơn của tôi | 5 | Thông báo đăng nhập có thể thiếu hành động trực tiếp | Đăng nhập ngay tại chỗ và trở lại đúng mục. |
| Chưa có đơn | 6 | Đứng cuối luồng | Thêm Khám phá tour, giữ vé xe ở lối riêng. |
| Lọc trạng thái | 7 | Nhiều nhãn trạng thái dễ khó hiểu | Ưu tiên cần thanh toán, sắp đi và lịch sử. |
| Lọc dịch vụ | 7 | Cần biết vé xe nằm ở đâu | Giữ lối đi tới vé xe ngay cạnh loại. |
| Lọc không có kết quả | 6 | Phải tự tìm điều kiện gây rỗng | Cho xóa bộ lọc trong trạng thái trống. |
| Tải đơn lỗi | 5 | Dễ nhầm với không có đơn sau giao dịch | Nêu lỗi, thời điểm đồng bộ và thử lại. |
| Vé chờ trả tiền | 7 | Vuốt mở chi tiết và nút thanh toán có mục tiêu khác nhau | Đặt nhãn rõ, vuốt chỉ xem, trả tiền phải xác nhận. |
| Vé đã xác nhận, đang đi hoặc hoàn tất | 7 | Thông tin hành động thay đổi theo trạng thái | Đưa bước tiếp theo lên trước, giữ mã để sao chép. |
| Vé hủy, hết hạn hoặc hoàn | 6 | Khó phân biệt hủy với đã nhận lại tiền | Tách tình trạng đơn khỏi tình trạng hoàn. |
| Tra cứu khi chưa đăng nhập | 6 | Màn đăng nhập có thể làm mất ý định | Hiện câu giải thích riêng và quay lại tra cứu. |
| Tra cứu theo mã, email hoặc điện thoại | 6 | Phạm vi chỉ gồm đơn của tài khoản | Nêu rõ phạm vi, chuẩn hóa khoảng trắng và định dạng. |
| Tra cứu đang tải | 6 | Không thấy truy vấn nào đang được xử lý | Giữ giá trị, khóa gửi trùng và xóa kết quả truy vấn cũ. |
| Kết quả tra cứu | 7 | Nhiều đơn cùng số điện thoại | Xếp mới nhất trước, hiện ngày và mã nổi bật. |
| Không tìm thấy đơn | 6 | Người dùng có thể nghi đơn bị mất | Cho sửa thông tin hoặc xem toàn bộ đơn. |
| Tra cứu lỗi | 5 | Lỗi máy chủ dễ bị quy cho số điện thoại | Tách sai định dạng, lỗi kết nối và hết phiên. |
| Chi tiết đơn đang tải | 5 | Có thể hiện vùng thay đổi trước khi biết quyền thao tác | Ẩn khu hành động đến khi trạng thái được xác nhận. |
| Chi tiết đơn | 6 | Tóm tắt gộp nhiều dòng chữ | Chia vé, thanh toán, lịch sử và hỗ trợ theo thứ tự. |
| Lỗi tải chi tiết đơn | 7 | Chạm để tải lại chỉ thể hiện qua chữ | Nút thử lại có vùng chạm đủ lớn. |
| Đổi ngày và lý do | 6 | Có thể nhầm gửi yêu cầu là đã đổi lịch | Hiện lịch cũ, ngày đề nghị, điều kiện xét duyệt. |
| Chọn ngày đổi | 7 | Ngày trùng chỉ được báo sau thao tác | Ghi ngày hiện có ngay trên bộ chọn. |
| Gửi đổi lịch | 6 | Phản hồi ngắn có thể bị bỏ qua | Đưa yêu cầu mới lên đầu lịch sử. |
| Lịch sử chưa có yêu cầu | 6 | Khối trống chiếm chỗ | Gói thành một hàng và mở rộng khi có dữ liệu. |
| Lịch sử chờ duyệt, đề xuất, duyệt hoặc từ chối | 6 | Nhiều trạng thái trong một đoạn văn | Mỗi yêu cầu một dòng thời gian, phân biệt trạng thái bằng chữ. |
| Lỗi tải lịch sử | 7 | Tải lại cả phần chưa có thời điểm | Hiển thị nhãn cũ và cho làm mới riêng. |
| Hộp xác nhận hủy | 7 | Nút xác nhận chung dễ bấm nhầm | Đổi thành Hủy đơn và Giữ đơn, nêu tiền cọc theo đơn nếu có. |
| Biểu mẫu hoàn tiền | 6 | Chưa rõ tiền về đâu và khi nào | Hiện phương thức hoàn theo dữ liệu, giữ lý do khi lỗi. |
| Đã nhận yêu cầu hủy hoặc hoàn | 6 | Toast dễ bị hiểu là đã hoàn tiền | Trạng thái chờ xét duyệt cố định tại đơn. |
| Mất phản hồi khi đổi, hủy hoặc hoàn | 8 | Khóa thao tác hợp lý, hướng kiểm tra chưa nổi bật | Dùng nút đồng bộ đơn, không gửi lại tự động. |

## 9. Cộng đồng

Mã nguồn · CommunityFragment, SavedPostLoader, CommunityActivity  
Bố cục · fragment_community, item_community_post, activity_community, bottom_sheet_comments

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Bảng tin | 7 | Ảnh tràn ngang tốt nhưng nhiều chip trước bài đầu | Giữ ô đăng, ba tab, đưa chủ đề vào hành động phụ. |
| Tải bảng tin | 5 | Spinner không cho biết hình dáng nội dung | Dùng một khung bài có avatar và ảnh, không lặp vô hạn. |
| Kéo làm mới hoặc lỗi làm mới | 6 | Lỗi im lặng nếu vẫn còn bài | Giữ bài, báo chưa cập nhật và cho thử lại. |
| Bảng tin rỗng | 6 | Không có gợi ý người đầu tiên | Mời chia sẻ một ảnh hoặc vào chủ đề. |
| Lỗi tải bảng tin | 6 | Phải biết thao tác kéo để khôi phục | Nút thử lại ngay tại lỗi và kéo để làm mới. |
| Bài chỉ có chữ | 7 | Dòng trống ảnh có thể phá nhịp đọc | Thu vùng ảnh, tăng khoảng cách thân bài vừa đủ. |
| Bài ảnh đơn | 8 | Tỉ lệ ảnh đa dạng, khung cao có thể che hành động | Giữ tỉ lệ và mở ảnh thật bằng một lần chạm. |
| Album nhiều ảnh | 7 | Ảnh sau nằm ở dải ngang thiếu chỉ số | Ghi số ảnh, cho vuốt liền mạch khi xem lớn. |
| Bài dài và thu gọn | 7 | Mở rộng có thể làm mất vị trí | Neo đoạn đang đọc và giữ trạng thái khi quay lại. |
| Thẻ mời tham gia chuyến đi | 7 | Liên kết được rút gọn nhưng chưa nêu quyền | Hiện tên lịch, quyền dự kiến và người mời. |
| Thích, bỏ thích hoặc lỗi | 7 | Mạng chậm dễ khiến người dùng bấm lại | Khóa riêng nút, chỉ phản hồi rung sau khi thành công. |
| Chia sẻ hệ thống | 6 | Nội dung trích dẫn có thể thiếu đường về bài | Xem trước nội dung và kèm liên kết công khai nếu có. |
| Chủ đề nổi bật | 6 | Chọn thẻ hiện tìm trong danh sách đang tải | Ghi tìm trong bảng tin hoặc mở danh sách chủ đề thực. |
| Chủ đề chưa có bài hoặc lỗi | 5 | Thông báo nhanh biến mất khi chưa đọc | Giữ danh sách và cho chọn chủ đề khác hoặc thử lại. |
| Bài đã lưu | 6 | Bài rút gọn cần tải thêm trước khi đọc | Giữ chiều cao tạm, phân biệt đã lưu với đang tải. |
| Đã lưu rỗng hoặc khách | 5 | Chưa đăng nhập và chưa lưu là hai nhu cầu khác nhau | Khách được mời đăng nhập, thành viên được dẫn về bảng tin. |
| Thử thách tuần | 7 | Ảnh nhiệm vụ, số người và xếp hạng cạnh tranh | Một hành động tham gia, điều kiện và hạn ở trên bảng điểm. |
| Đã tham gia thử thách | 7 | Trạng thái có thể bị nhầm với nút tham gia | Đổi sang xem bài đã gửi, hiển thị kết quả xét duyệt nếu có. |
| Không có thử thách | 6 | Khoảng trống không có đường tiếp | Hiện thời gian kỳ tiếp nếu biết, mở bài cộng đồng. |
| Bảng xếp hạng tuần | 6 | Xếp hạng trình bày dạng chữ liền | Tách từng hạng và điểm, đánh dấu người dùng bằng chữ. |
| Bảng tin phụ khi soạn bài | 4 | Activity thứ hai vẫn tải nền và có bộ tab riêng | Chỉ mở lớp soạn trên bảng tin gốc, tránh hai ngăn xếp. |
| Đã lưu trong màn phụ | 5 | Bố cục khác tab chính dù cùng nội dung | Dùng chung thẻ, thao tác và xử lý tải từng bài. |
| Thử thách và xếp hạng màn phụ | 5 | Có thêm nhánh tải bảng điểm và tiêu đề riêng | Dùng cùng mẫu thử thách, phân biệt bảng rỗng và lỗi. |
| Bình luận nhanh | 7 | Bảng mở rộng nhanh nhưng luồng trả lời ở màn khác | Giữ ô nhập trên bàn phím và nêu rõ số phản hồi. |
| Đang tải bình luận nhanh | 6 | Thay nội dung cũ bằng trạng thái chờ | Giữ bản nháp và vị trí khi tải thêm. |
| Bình luận nhanh rỗng hoặc lỗi | 7 | Chạm dòng chữ để tải lại khó nhận biết | Trống thì mời bình luận, lỗi thì đặt nút thử lại. |
| Bình luận nhanh đang gửi hoặc mất mạng | 7 | Rủi ro gửi lại trùng | Giữ nội dung và tải lại bình luận trước khi cho gửi lại. |

## 10. Bài viết và đăng bài

Mã nguồn · CommunityActivity, CommunityPostDetailActivity  
Bố cục · activity_community_post_detail, bottom_sheet_post

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Chi tiết bài | 7 | Ảnh đầu và thông tin tác giả chưa bao trọn album | Dùng chung album của bảng tin, dẫn đến đúng bình luận. |
| Bài mở từ thông báo đang tải | 5 | Có thể thiếu nội dung khi chỉ có mã bài | Khung chờ cho tên, nội dung và ảnh. Ẩn hành động đến khi có dữ liệu. |
| Bài cũ hoặc lỗi cập nhật | 6 | Dữ liệu truyền từ bảng tin có thể cũ | Ghi chưa đồng bộ, giữ bản đang xem và cho thử lại. |
| Thích, lưu và chia sẻ tại chi tiết | 7 | Trạng thái có thể khác khi quay về bảng tin | Đồng bộ theo mã bài, cập nhật đúng hàng. |
| Đọc bình luận phân cấp | 6 | Khối chữ khó nhận ra quan hệ trả lời | Thụt một cấp, nối theo tác giả gốc và thu gọn nhánh dài. |
| Phản hồi bình luận | 7 | Nguy cơ gửi nhầm người sau khi đổi mục tiêu | Giữ tên đang trả lời và nút hủy rõ ràng. |
| Đang tải, trống hoặc lỗi bình luận chi tiết | 6 | Một vùng thông báo dùng cho nhiều tình huống | Cho phép soạn trong lúc đọc, tải lại độc lập. |
| Xác nhận báo cáo bài | 7 | Nội dung xác nhận thiếu ngữ cảnh bài | Hiện tác giả và trích đoạn trước khi gửi. |
| Kết quả gửi báo cáo | 6 | Chưa phân biệt thất bại với chưa biết kết quả | Báo tiếp nhận hay cần kiểm tra lại, tránh gửi trùng. |
| Soạn bài mới | 6 | Tiêu đề và nội dung có thể thừa với bài ảnh | Ưu tiên nội dung, tiêu đề tùy chọn, xem trước ảnh. |
| Soạn bài thử thách | 6 | Yêu cầu ảnh và hashtag chỉ dễ thấy khi bị lỗi | Ghim điều kiện, tự điền thẻ bắt buộc có thể đọc được. |
| Bộ chọn ảnh hệ thống | 7 | Quay lại từ trình chọn dễ mất ngữ cảnh | Giữ chữ và ảnh trước đó nếu người dùng bấm hủy. |
| Kiểm tra định dạng và giới hạn ảnh | 6 | Giới hạn 8 MB biết muộn | Ghi trước khi chọn và cho đổi tệp khi quá dung lượng. |
| Đang tải ảnh lên | 6 | Nút đăng có thể được chờ mà thiếu tiến trình | Khóa đăng trong lúc tải, cho đổi hoặc hủy nếu hỗ trợ. |
| Ảnh đã đính kèm | 5 | Thông báo chữ khó xác nhận đúng ảnh | Hiện ảnh thu nhỏ và thao tác thay hoặc gỡ. |
| Tải ảnh lỗi | 6 | Phải chọn lại tệp | Thử lại đúng ảnh, giữ lời mô tả. |
| Đăng bài chờ, thất bại hoặc đã tham gia | 6 | Trùng thử thách không phải lỗi mạng | Phân biệt kết quả và cho xem bài đã tham gia. |
| Đăng thành công | 7 | Về bảng tin có thể không thấy bài mới | Cuộn đến bài mới hoặc báo đang chờ duyệt. |

## 11. Trợ lý và cuộc trò chuyện

Mã nguồn · AiChatActivity, ItineraryFragment  
Bố cục · activity_ai_chat, fragment_itinerary, item_chat_message

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Lần đầu mở trợ lý | 7 | Vừa có tiêu đề tab vừa có banner và bộ chọn | Để người dùng thấy ngay điểm đến, số ngày và ô hỏi. |
| Màn chat độc lập | 5 | Có header riêng, chưa thấy đường vào trực tiếp từ tab hiện tại | Dùng chung bộ soạn, chỉ duy trì nếu cần liên kết trực tiếp. |
| Chọn ảnh điểm đến | 7 | Bốn ảnh đẹp nhưng dễ tưởng chỉ hỗ trợ bốn nơi | Hiện lối nhập nơi khác và viền ảnh đã chọn. |
| Nhập nơi tùy chọn | 6 | Nhập trống rồi đóng có thể không thay đổi gì | Giữ hộp thoại, báo lỗi tại ô và hỗ trợ dấu tiếng Việt. |
| Tăng giảm ngày | 7 | Giới hạn một đến ba mươi ngày chủ yếu thể hiện qua độ mờ | Đọc số ngày mới, khóa rõ hai biên. |
| Chọn sở thích | 6 | Chọn đơn chưa cho kết hợp trải nghiệm | Nếu cần nhiều sở thích cho phép thêm trong câu hỏi. |
| Soạn chi phí hoặc lịch trình | 6 | Tên hành động dễ hiểu là gửi trực tiếp | Đưa bản nháp vào ô nhiều dòng và chỉ gửi khi nhấn Gửi. |
| Chuyển địa điểm từ Khám phá | 7 | Địa điểm mới có thể xung đột bản nháp | Cập nhật bộ chọn riêng, giữ nguyên chữ đã sửa. |
| Hộp thay bản nháp | 8 | Có lựa chọn giữ hoặc thay nhưng đoạn mới dài | Cho xem hai dòng chính và đánh dấu điểm khác. |
| Đã gửi câu đầu | 4 | Bộ chỉnh chuyến đi biến mất sau khi gửi | Đặt Chỉnh chuyến đi trên luồng chat, trở về không mất lịch sử. |
| Đang chờ AI | 6 | Thanh trạng thái khó phát hiện trong đoạn dài | Gắn chỉ báo đang trả lời dưới câu hỏi và cho phép nhập tiếp. |
| Câu trả lời AI | 6 | Văn bản dài chưa có phân cấp theo ngày | Chia đề mục, thời gian và dự toán khi câu trả lời có cấu trúc. |
| Mất mạng hoặc phản hồi trống | 7 | Tin lỗi có gửi lại nhưng dễ nhầm đã lưu vào lịch sử | Hiện ngay bên dưới tin và tách khỏi ngữ cảnh lần sau. |
| Gửi lại khi đang gõ câu khác | 8 | Cần giữ bản nháp mới và tránh nhân đôi câu cũ | Thay tại chỗ tin lỗi, không xóa văn bản khác. |

## 12. Lịch trình đã lưu

Mã nguồn · ItineraryFragment, ItineraryAdapter  
Bố cục · fragment_itinerary, item_itinerary, bottom_sheet_itinerary

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Mở danh sách đã lưu | 7 | Nút đổi tên sau khi mở, người dùng có thể mất định hướng | Giữ nhãn quay về trò chuyện và vị trí trong chat. |
| Khách xem danh sách | 7 | Lời mời đăng nhập nằm xa nút tạo | Một hành động đăng nhập và giải thích lợi ích lưu. |
| Đang tải lịch trình | 4 | Chữ chưa có lịch trình có thể hiện trước dữ liệu | Tách đang tải, trống thật và không tải được. |
| Lịch trình rỗng | 5 | Khối chữ không gợi bước tiếp theo | Nêu Tạo lịch trình và đặt nút trong tầm tay. |
| Lịch trình ngoại tuyến | 5 | Bản lưu có thể bị tưởng mới nhất | Ghi dữ liệu cũ, cho thử đồng bộ. |
| Không lấy được lịch trình | 4 | Khi không có cache app báo như chưa có lịch | Nêu lỗi và thử lại thay cho danh sách rỗng. |
| Thẻ lịch trình cá nhân | 7 | Tên, nơi và số ngày tranh chỗ với xóa | Cho mở toàn thẻ, hành động xóa tách biệt. |
| Tạo lịch trình | 7 | Nhập số ngày bằng tay dễ sai | Bộ tăng giảm đồng nhất với trợ lý, giữ tên và nơi. |
| Xác nhận xóa lịch | 7 | Rủi ro nhầm lịch cùng tên | Hiện điểm đến và số ngày, nhấn rõ hậu quả. |
| Tạo hoặc xóa đang chờ và lỗi | 6 | Phản hồi chỉ qua tin ngắn | Đánh dấu đúng thẻ đang xử lý, cho thử lại. |

## 13. Biên tập hành trình

Mã nguồn · ScheduleEditorActivity  
Bố cục · activity_schedule_editor, bottom_sheet_add_stop, item_schedule_stop, view_map_marker

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Đang tải lịch trình cụ thể | 6 | Nhiều vùng điều khiển trước khi dữ liệu về | Giữ tên, hiện khung ngày, khóa thao tác phụ thuộc dữ liệu. |
| Lỗi mở lịch trình | 6 | Phải biết chạm vào số liệu để thử lại | Nút tải lại riêng, giải thích quyền truy cập nếu bị từ chối. |
| Tổng quan dạng danh sách | 6 | Chi phí, CO₂, mời và cọc cùng xuất hiện | Ưu tiên lịch theo ngày, đưa cộng tác vào nhóm phụ và giữ tổng gọn ở đáy. |
| Chưa có điểm dừng | 5 | Có biểu mẫu nhưng không có bước khởi đầu rõ | Đề nghị thêm điểm đầu hoặc tìm trên bản đồ. |
| Thẻ điểm dừng | 7 | Số thứ tự và ngày dễ lẫn | Dòng thời gian theo ngày, giờ là mốc chính và giá là thông tin phụ. |
| Menu điểm dừng | 5 | Quá nhiều thao tác ngang cấp | Tách xem, sửa, di chuyển và xóa. Xóa có màu cảnh báo. |
| Thêm điểm bằng tay | 6 | Tên, ngày, giờ và tiền nhập cùng lúc | Chọn ngày trong phạm vi lịch, định dạng tiền khi gõ và giữ dữ liệu lỗi. |
| Chọn giờ hoặc sửa giờ | 7 | Chưa chỉ chồng lịch | Hiện hai mốc liền trước và sau, cảnh báo trùng. |
| Kéo thả điểm | 7 | Khó thấy có thể kéo và giới hạn theo ngày | Hiện tay nắm và đường đích, chỉ rung khi thứ tự đổi. |
| Đẩy lên hoặc xuống | 7 | Là đường thay thế tốt nhưng nằm sâu | Gắn mô tả vị trí mới và giữ tiêu điểm. |
| Hộp xóa điểm dừng | 7 | Không rõ thay đổi được lưu khi nào | Hiện tên, ngày, tác động chi phí và nút giữ lại. |
| Đang lưu thay đổi | 5 | Nhiều thao tác liên tục khó biết lần lưu cuối | Một nhãn Đang lưu cạnh tên, không hiện chuỗi thông báo. |
| Lưu lỗi hoặc chưa đồng bộ | 6 | Rời màn hình có thể mất sửa đổi | Nêu còn thay đổi chưa lưu, giữ bản nháp, hỏi trước khi bỏ. |
| Nhân bản lịch | 6 | Người dùng khó biết đang sửa bản nào | Đặt tên bản sao và chuyển sang bản mới khi đã xác nhận. |
| Xin tham gia lịch | 6 | Khó phân biệt đã gửi với được duyệt | Hiện trạng thái tham gia phụ thuộc phản hồi thực. |
| Mời cộng tác | 6 | Ô email nằm trong trang chỉnh lịch làm loãng tác vụ | Gom nhóm cộng tác, xác minh người nhận, cho biết quyền trước gửi. |
| Tổng chi phí và carbon | 6 | Số ước tính dễ bị xem như số thanh toán | Ghi dự kiến, nêu thiếu dữ liệu CO₂, không sinh giá trị thay thế. |
| Mở đặt cọc | 6 | Chuyển ứng dụng có thể gây bất ngờ | Nêu sẽ mở web và có thể đăng nhập lại, giữ lịch hiện tại. |
| Đã cọc hoặc không mở được trình duyệt | 6 | Nút bị khóa hoặc thông báo thoáng qua | Cho xem thông tin cọc đã biết hoặc sao chép liên kết đúng lịch. |
| Bản đồ trong trình sửa | 6 | Nhiều lớp tìm, bộ lọc, ghim, đáy tính tiền | Khi ở bản đồ ưu tiên tìm và thêm, thu nhỏ phần tóm tắt. |
| Tải địa điểm gợi ý | 5 | Nền bản đồ có thể trống trước ghim | Hiện trạng thái trên thanh tìm, cho thử lại riêng. |
| Tìm đối tác hoặc địa điểm | 6 | Kết quả gợi ý và điểm đã chọn dùng chung bản đồ | Phân biệt ghim đánh số với ghim gợi ý bằng hình dạng. |
| Bộ lọc danh lam, ăn uống, cà phê, lưu trú và xe | 6 | Nhiều chip nằm ngoài vùng nhìn | Đưa mục đang chọn vào giữa dải, một nút tất cả. |
| Không có kết quả hoặc lỗi tìm | 5 | Thông báo ngắn biến mất khi đang đọc bản đồ | Thông báo ngay dưới truy vấn, giữ ghim lịch trình. |
| Xóa ghim tìm kiếm | 7 | Từ Pin dễ lẫn với điểm đã lưu | Nêu số kết quả tạm, không tác động điểm lịch trình. |
| Định vị lại tọa độ | 5 | Chạm nhầm có thể dời điểm | Hiện ghim xem trước và Xác nhận vị trí, giữ Hủy ở cùng vùng. |
| Bảng xem địa điểm | 7 | Ảnh, sao, giờ mở cửa và nhiều nút cùng cấp | Đưa thêm vào lịch lên trước, chia sẻ và ứng dụng ngoài làm phụ. |
| Địa điểm chưa có giờ, đánh giá hoặc tải lỗi | 6 | Thiếu dữ liệu dễ bị đọc là địa điểm đóng cửa | Dùng chưa có thông tin, cho tải lại hoặc mở bản đồ ngoài. |
| Thêm từ ghim | 6 | Cần biết ghim vào ngày nào | Chọn ngày và giờ trước khi thêm, làm nổi điểm vừa thêm. |
| Xem chặng giữa hai điểm | 6 | Cần ghim cả hai đầu nhưng hướng dẫn xuất hiện muộn | Cho biết điểm nào thiếu tọa độ, mở đúng điểm để chỉnh. |
| Chặng có quãng đường và thời gian | 7 | Dùng từ tối ưu khi chưa có so sánh tuyến | Ghi thời gian dự kiến, phương tiện và điểm đầu cuối. |
| Chặng lỗi hoặc không có đường | 6 | Người dùng khó phân biệt tuyến mới với cũ | Giữ tên cặp điểm, nêu chưa có đường, không vẽ đường giả. |
| Chỉ đường ngoài hoặc đặt xe chặng | 6 | Hai lựa chọn có mục đích khác nhau | Bàn giao điểm đi và đến rõ ràng, không tự đặt. |
| Chia sẻ địa điểm hệ thống | 7 | Tên địa điểm chưa chắc đủ định vị | Cho xem nội dung kèm liên kết trước khi chọn nơi gửi. |

## 14. Bản đồ độc lập

Mã nguồn · InteractiveMapActivity  
Bố cục · activity_interactive_map, view_map_marker

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Mở bản đồ và tải địa điểm phổ biến | 6 | Có bản đồ trước khi số ghim sẵn sàng | Khóa tạo tuyến đến khi đủ điểm, nêu phạm vi dữ liệu. |
| Tìm địa điểm | 5 | Phản hồi cũ có thể thay truy vấn mới | Chỉ nhận kết quả mới nhất, giữ chữ đã gõ. |
| Không tìm thấy địa điểm | 4 | Có thể giữ ghim cũ trông như kết quả mới | Xóa lớp kết quả cũ và tuyến liên quan, cho sửa từ khóa. |
| Lỗi tải địa điểm | 5 | Không biết đang xem dữ liệu cũ | Thông báo đang giữ kết quả trước, cho tải lại. |
| Ghim và bảng xem nhanh | 7 | Ảnh ghim đẹp nhưng tên dài có thể cắt | Xem tên và địa chỉ đầy đủ tại bảng đáy, có lối đóng rõ. |
| Xem đường đến một địa điểm | 3 | Tự chọn điểm đầu khác đầu tiên | Hỏi người dùng đi từ đâu, giữ đích đã chọn. |
| Chọn tuyến nhiều điểm | 3 | Tự lấy năm kết quả đầu có thể tạo tuyến vô nghĩa | Cho chọn từ hai đến năm điểm theo thứ tự và xác nhận. |
| Chưa đủ điểm | 6 | Nút bị khóa thiếu hướng dẫn dài hạn | Giải thích cần thêm một điểm ngay cạnh nút. |
| Tính đường và hiển thị kết quả | 6 | Số km không nói rõ hành trình đang xem | Hiện thứ tự chặng và phương tiện, chỉ cập nhật tuyến khi đủ dữ liệu. |
| Lỗi tuyến đường | 5 | Cảnh báo ngắn có thể lẫn với tuyến trước | Nêu đường cũ được giữ và cho thử lại chặng vừa chọn. |
| Mở trợ lý từ bản đồ | 5 | Chuyển tab nhưng không truyền địa điểm đã chọn | Gợi ý địa điểm đã chọn trong bộ soạn, không tự gửi. |

## 15. Ăn uống

Mã nguồn · LocalFoodActivity, FoodDetailActivity, ReservationFields  
Bố cục · activity_local_food, item_food_card, activity_food_detail

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Danh sách quán | 7 | Hai cột tiện nhìn ảnh, địa chỉ dài dễ cắt | Ưu tiên tên, khu vực và giá, địa chỉ đầy đủ ở chi tiết. |
| Đang tải quán | 5 | Chỉ có chỉ báo tròn, khó biết nội dung sẽ về | Khung chờ đúng lưới hai cột, báo đang tải cho trình đọc. |
| Chưa có quán | 5 | Dùng chung thông báo với tải thất bại | Chỉ hiện danh sách rỗng khi tải thành công. |
| Lỗi danh sách quán | 4 | Có thể tưởng không có nhà hàng | Nêu lỗi và cho thử lại ngay. |
| Thông tin quán và mô tả | 7 | Không phải quán nào cũng có mô tả đầy đủ | Dùng ảnh thật và địa chỉ, ẩn khối rỗng. |
| Chi tiết chưa tải mới | 6 | Chưa rõ dữ liệu nào còn dùng được | Gắn trạng thái cũ ở tên quán, tải lại trước gửi. |
| Chọn ngày đặt bàn | 7 | Chọn ngày tách khỏi giờ | Gom dòng ngày giờ và cho sửa độc lập. |
| Chọn giờ đặt bàn | 6 | Giờ đã qua hoặc ngoài giờ mở cửa dễ bị chọn | Chặn giờ đã qua, chỉ giới hạn theo giờ mở nếu có dữ liệu. |
| Nhập số khách | 6 | Nhập tay dễ nhập 0 hoặc ký tự | Bộ đếm, nêu giới hạn hợp lệ tại trường. |
| Xác nhận đặt bàn | 7 | Nhiều số trong một đoạn | Tách tên quán, ngày, giờ, khách và cho chỉnh sửa. |
| Đang đặt và đặt thành công | 6 | Tin thành công ngắn dễ mất | Giữ mã đặt nếu có, cho xem lại thông tin. |
| Thiếu đăng nhập hoặc hết chỗ | 5 | Lỗi cần hành động khác nhau | Đăng nhập và trở về đơn, hoặc mở sửa ngày giờ. |
| Mất phản hồi khi đặt bàn | 5 | Chưa có điểm đến để đối soát rõ | Giữ thông tin yêu cầu và lối kiểm tra trước khi đặt lại. |

## 16. Di chuyển

Mã nguồn · TransportActivity, TransportDetailActivity, ReservationFields  
Bố cục · activity_transport, item_transport_card, activity_transport_detail

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Chuyến xe | 7 | Tên tuyến và giá cạnh tranh với ảnh | Làm rõ điểm đi, đến, ngày và giá mỗi chỗ. |
| Thuê xe | 6 | Dùng chung thẻ với tuyến cố định | Nêu giá thuê theo thời gian và sức chứa theo dữ liệu. |
| Vé xe của tôi | 6 | Nút hủy nổi bật hơn thông tin hành trình | Ưu tiên xem vé, hủy đặt ở nhóm phụ. |
| Đang chuyển tab xe | 6 | Nội dung có thể nhảy khi đổi chiều cao | Chỉ báo tại tab đang chọn và bỏ qua phản hồi cũ. |
| Không có chuyến xe | 6 | Không có gợi ý thay thế | Gợi ý đổi sang thuê xe. |
| Không có xe thuê | 6 | Cần phân biệt không khả dụng với hết xe | Hướng sang danh sách chuyến. |
| Chưa có vé xe | 6 | Chưa có bước tiếp theo | Đi thẳng về chuyến xe. |
| Lỗi từng danh sách xe | 4 | Lỗi thuê hoặc vé có thể giữ chữ của tab trước | Thông báo theo đúng tab và thử lại tại chỗ. |
| Chi tiết chuyến xe | 7 | Thông tin phát thải có thể che giờ khởi hành | Đặt tuyến, giờ và giá trước, giữ nhãn ước tính. |
| Chi tiết thuê xe | 6 | Chọn chỗ chung với đặt chuyến dễ gây nhầm | Giải thích đơn vị thuê và điều kiện riêng. |
| Chọn ngày và số chỗ | 6 | Số ghế chưa gắn sức chứa còn lại | Giới hạn theo dữ liệu, hiển thị tổng dự kiến. |
| Xác nhận đặt xe | 7 | Chưa nổi bật loại đặt | Nhắc rõ vé hoặc thuê, ngày và số chỗ. |
| Đang đặt và có vé | 6 | Hoàn tất qua thông báo ngắn | Mở đúng tab vé và làm nổi vé mới. |
| Không còn chỗ hoặc chưa đăng nhập | 5 | Người dùng dễ phải đi lại từ đầu | Giữ biểu mẫu, mở đúng phần sửa hoặc đăng nhập. |
| Đặt xe chưa rõ kết quả | 6 | Hướng dẫn kiểm tra nhưng thiếu lối tắt | Mở Vé của tôi và khóa gửi lặp. |
| Hủy vé xe | 7 | Cần tránh hủy nhầm khi nhiều vé | Nhắc tuyến, mã và ngày cùng nút giữ vé. |
| Hủy thất bại hoặc mất mạng | 6 | Thông báo tải lại phụ thuộc người dùng nhớ | Đồng bộ trạng thái và chỉ mở hủy lại khi xác minh. |

## 17. Hồ sơ và hộ chiếu

Mã nguồn · ProfileFragment  
Bố cục · fragment_profile, bottom_sheet_edit_profile

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Hồ sơ khách | 7 | Ảnh bìa đẹp nhưng khu bên dưới còn trống | Đưa lợi ích lưu chuyến và đăng nhập lên cùng khối, giữ quyền xem trợ giúp. |
| Hồ sơ thành viên | 7 | Danh sách dài gồm cả giao dịch và tùy chỉnh | Gom Chuyến đi, Tài sản và Tài khoản, đưa đơn đang xử lý lên đầu. |
| Thông tin đang cập nhật | 6 | Tên hoặc email có thể bị thay bằng thông báo mạng | Dùng nhãn đồng bộ phụ và giữ dữ liệu nhận diện. |
| Số dư ví trên hồ sơ | 6 | Số dư dễ lộ khi chia sẻ màn hình | Cho che số dư, tải lỗi thì hiện Xem ví. |
| Hộ chiếu chưa có tour | 7 | Chưa nói rõ điều kiện nhận dấu là tour hoàn tất | Nêu điều kiện và mở danh sách chuyến phù hợp. |
| Hộ chiếu có dấu | 7 | Nhãn chữ dài trông giống thẻ đơn | Dấu theo tên địa phương nếu có dữ liệu, ghi ngày và mở đúng đơn. |
| Hộ chiếu tải lỗi | 4 | Cả khu vực biến mất, tưởng mất thành tích | Giữ tiêu đề, thông báo tạm chưa đồng bộ, tải lại riêng. |
| Thành tích tuần | 7 | Dễ lẫn điểm thưởng dự kiến với đã nhận | Tách phần thưởng và trạng thái, mở đúng thử thách hiện tại. |
| Đã xem gần đây | 7 | Lưới ở cuối hồ sơ, khó quay lại tour | Hiện số lượng và khôi phục thẻ gần nhất khi trở lại. |
| Xóa lịch sử xem | 5 | Xóa ngay không khôi phục được | Cho hoàn tác trong vài giây, không xóa mục yêu thích. |
| Sửa hồ sơ | 7 | Chỉ tên và điện thoại, chưa nêu email đổi ở đâu | Thêm liên kết đổi email riêng, giữ trường khi bị từ chối. |
| Đang lưu hoặc lưu hồ sơ lỗi | 5 | Thiếu tín hiệu khi mạng chậm | Nút bận tại bảng, thông báo tại trường lỗi, chỉ đóng khi đã lưu. |
| Đổi giao diện | 8 | Ba lựa chọn đủ nhưng có thể gián đoạn vị trí | Chọn theo hệ thống, sáng, tối và giữ tab, vị trí. |
| Đăng xuất | 5 | Chạm một lần có thể mất ngữ cảnh | Hỏi lại khi có dữ liệu chưa gửi, phân biệt đăng xuất thiết bị khác. |

## 18. Yêu thích và ưu đãi

Mã nguồn · FavoritesActivity, FavoriteCatalog, VouchersActivity, PromotionsActivity  
Bố cục · activity_simple_list, activity_promotions, item_favorite_card, item_coupon_card

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Tải yêu thích | 6 | Chờ nhiều trang dữ liệu mới thấy mục đầu | Hiện đợt đầu trước, tiếp tục tải không chặn thao tác. |
| Danh sách yêu thích | 7 | Hình thức thẻ khác lưới khám phá | Dùng cùng quy ước tên, giá và nút lưu, chạm cả thẻ. |
| Yêu thích rỗng | 5 | Thiếu gợi ý cách lưu | Minh họa nút tim và lối sang Khám phá. |
| Yêu thích tải lỗi | 6 | Chưa rõ mục còn được lưu hay không | Giữ danh sách đã thấy và thử lại phần lỗi. |
| Xem mục đã lưu đang tải | 6 | Chờ tải đối tượng chi tiết trước chuyển màn | Phản hồi ngay trên thẻ, tránh chạm mở đôi. |
| Xác nhận bỏ lưu | 7 | Hộp thoại ngắt việc duyệt khi bỏ nhiều mục | Cho hoàn tác sau bỏ lưu khi API hỗ trợ. |
| Kho mã cá nhân | 7 | Mã dài và mô tả chung dễ thiếu điều kiện | Ưu tiên quyền lợi, hạn và điều kiện, mã có nút sao chép riêng. |
| Sao chép mã | 7 | Phản hồi ngắn trùng thông báo hệ thống | Đổi nhãn cục bộ và giữ mã dễ đọc. |
| Kho mã trống | 6 | Chưa hướng sang nơi nhận mã | Mở Ưu đãi hoặc quay về đặt không mã. |
| Kho mã đang tải hoặc lỗi | 5 | Lỗi phản hồi trước đây có thể thành kho rỗng | Hiện đang tải, lỗi có nút thử lại riêng. |
| Danh sách ưu đãi | 6 | Nguồn mã đã lưu và tên chiến dịch dễ lẫn | Phân biệt có thể nhận, đã lưu và đổi bằng điểm. |
| Tải ưu đãi, trống hoặc lỗi | 5 | Không có mã và tải thất bại từng chung một khung | Chỉ báo lỗi khi cần, nút tải lại và đường về kho. |
| Nhận mã | 6 | Khó xác nhận mã đã vào ví chưa | Sau thành công đổi sang Đã nhận và mở kho, khóa nhận lặp. |
| Đổi 1.000 điểm | 7 | Biết số trừ nhưng chưa thấy số còn lại | Hiện quyền lợi và số dư dự kiến khi có dữ liệu. |
| Đổi hoặc nhận chưa rõ kết quả | 6 | Phải đi tìm kho thủ công | Đặt nút kiểm tra kho ngay trong thông báo. |

## 19. Ví xanh

Mã nguồn · WalletActivity  
Bố cục · activity_wallet, bottom_sheet_wallet_action, item_wallet_tx

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Tổng quan ví | 7 | Sáu thao tác ngang hàng làm tiền và điểm dễ lẫn | Nhóm tiền, điểm và ngân hàng, hiển thị hai đơn vị riêng. |
| Ví chưa kích hoạt | 5 | Nút nằm gần tiêu đề, hành động khác có thể gây nhầm | Một lời mời kích hoạt kèm giải thích trước các giao dịch. |
| Đang kích hoạt, thành công hoặc lỗi | 6 | Cần biết lúc nào có thể thực hiện giao dịch | Đóng băng nút kích hoạt, cập nhật tình trạng khi máy chủ xác nhận. |
| Đang đọc số dư | 5 | Có thể hiểu số tạm là số thực | Dùng khung chờ, không lấy số 0 thế số dư chưa xác định. |
| Không đọc được số dư | 6 | Thông báo lỗi thay số lớn, khó đọc | Chữ lỗi nhỏ có thử lại và thời điểm số dư gần nhất. |
| Lịch sử giao dịch | 7 | Số có dấu tốt nhưng mã trạng thái khó hiểu | Nhóm theo ngày, nhãn tiếng Việt và trạng thái bằng chữ. |
| Lịch sử trống | 5 | Mảng trắng dễ bị hiểu như mất dữ liệu | Nêu chưa có giao dịch sau phản hồi thành công. |
| Lịch sử tải lỗi | 6 | Cảnh báo ngắn không đủ khi cần đối soát | Nút tải lại ngay trong lịch sử, giữ số dư nếu vẫn đúng. |
| Xem trạng thái giao dịch | 5 | Chạm dòng chỉ nhận thông tin ngắn | Bảng chi tiết gồm mã, thời gian, trạng thái, tiền và nơi liên hệ. |
| Nạp tiền | 6 | Số tiền thiếu hỗ trợ nhập theo nghìn | Định dạng khi gõ, hiển thị ngưỡng được phép. |
| Rút tiền | 6 | Dễ chọn nhầm nơi nhận | Nêu ngân hàng đích và số cuối tài khoản khi có, giữ số 0 đầu. |
| Chuyển tiền | 6 | Email và tiền cần đối chiếu trước xác nhận | Tách người nhận và số tiền bằng cỡ chữ, cho sửa nhanh. |
| Đổi điểm lấy voucher | 6 | Không thấy ngay giá trị đổi và quy tắc | Hiển thị tỷ lệ được máy chủ công bố trước khi gửi. |
| Chuyển điểm | 6 | Giống chuyển tiền nhưng đơn vị khác | Ghi điểm ở ô và nút xác nhận, không dùng ký hiệu tiền. |
| Liên kết ngân hàng | 7 | Ba trường cần độ chính xác cao | Gợi ý tên ngân hàng, nêu dạng tên chủ tài khoản, che số khi xem lại. |
| Sai số, vượt ngưỡng hoặc sai người nhận | 6 | Thông báo chung có thể xa trường | Lỗi ngay dưới ô, đưa tiêu điểm về giá trị cần sửa. |
| Hộp xem lại giao dịch | 7 | Xác nhận chung chưa nhắc chính thao tác | Ghi động từ cùng đơn vị trên nút, người nhận bên trên. |
| Đang gửi giao dịch | 7 | Không thể đóng khi chờ, thiếu chỉ dẫn nếu kéo dài | Nêu chưa hoàn tất và đường kiểm tra sau thời gian chờ. |
| Đã gửi chờ đối soát | 7 | Người dùng có thể kỳ vọng số dư thay đổi ngay | Hiện mục chờ trong lịch sử, không hiển thị hoàn tất trước xác nhận. |
| Đổi thành công hoặc giao dịch hoàn tất | 7 | Tin thoáng qua không dẫn tới kết quả | Cho xem mã mới hoặc giao dịch tương ứng. |
| Từ chối giao dịch | 6 | Chưa nêu nguyên nhân có thể sửa | Giữ trường đã nhập và giải thích theo phản hồi máy chủ. |
| Mất kết nối sau gửi | 8 | Đã có hướng kiểm tra ví, cần dễ tìm bản ghi | Đưa giao dịch mới nhất lên đầu, không tự gửi lại. |

## 20. Thông báo

Mã nguồn · NotificationsActivity  
Bố cục · activity_notifications, item_notification

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Hộp thư khách | 7 | Đăng nhập cần giữ ý định quay lại hộp thư | Nút đăng nhập ngay trên thông báo trống. |
| Đang tải thông báo | 6 | Vòng tròn không gợi cấu trúc | Khung chờ vài hàng, giữ thao tác đọc tất cả chưa khả dụng. |
| Danh sách đã đọc và chưa đọc | 7 | Nhãn lặp lại ở mọi dòng | Đậm tiêu đề chưa đọc, chấm kèm nhãn đọc màn hình và thời gian. |
| Hộp thư rỗng | 7 | Có thông báo nhưng thiếu bối cảnh | Nêu sẽ nhận cập nhật đơn và tương tác tại đây. |
| Tải hộp thư lỗi | 7 | Thử lại bằng chữ hơi kín | Nút tải lại rõ, giữ nhãn số chưa đọc nếu có. |
| Đọc một hoặc tất cả | 6 | Lỗi cập nhật dễ làm sai trạng thái hiển thị | Chỉ đổi khi xác nhận, cho đồng bộ lại. |
| Mở thông báo đơn hoặc bài | 7 | Đích có thể không tồn tại hoặc chưa đủ quyền | Mở đúng đối tượng, giữ vị trí khi quay lại và có phương án đọc nội dung. |
| Hộp xem nội dung khác | 6 | Hộp thoại dài khó quét | Tiêu đề ngắn, nội dung cuộn được, chỉ thêm hành động có đích. |

## 21. Bảo mật

Mã nguồn · AccountSecurityActivity  
Bố cục · activity_account_security, item_session

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Tổng quan xác thực | 6 | Trạng thái và số phiên cùng khối chữ | Chia thành hai dòng và nêu email đang dùng theo dạng che. |
| Đang tải bảo mật hoặc lỗi | 5 | Tổng quan và phiên có thể về lệch nhau | Hiện tiến trình từng mục, tải lại riêng phần lỗi. |
| Đổi mật khẩu | 6 | Yêu cầu độ dài báo muộn | Nêu quy tắc trước nhập, cho xem hoặc ẩn, báo lỗi mật khẩu cũ tại ô. |
| Kết quả đổi mật khẩu | 6 | Thông báo thành công chưa nêu ảnh hưởng phiên | Đóng phần đã xong, xóa mật khẩu đã nhập, nêu tình trạng phiên thực. |
| Đổi email | 6 | Xin mã và xác nhận cùng vùng dễ bấm sai thứ tự | Tách bước nhập email, gửi mã và xác nhận. |
| Xác nhận email bằng OTP | 6 | Mã đến email mới nhưng có thể sửa địa chỉ sau gửi | Hiện email nhận mã và buộc gửi lại khi đổi. |
| Mã sai hoặc không nhận được | 5 | Thiếu thời điểm xin mã tiếp | Tách lỗi định dạng với mã hết hạn, giữ email và cho gửi lại. |
| Phiên thiết bị | 6 | Danh sách thiếu dấu hiệu ưu tiên thiết bị hiện tại | Đưa thiết bị này lên đầu, nhãn thời gian địa phương. |
| Xác nhận đăng xuất nơi khác | 8 | Có giải thích thiết bị hiện tại giữ đăng nhập | Bổ sung số phiên bị ảnh hưởng khi biết chắc. |
| Thu hồi đang xử lý hoặc lỗi | 6 | Có thể tưởng đã đăng xuất mọi thiết bị | Nút bận và tải lại phiên, chỉ xác nhận khi dữ liệu khớp. |

## 22. Trợ giúp, giao diện và hệ thống

Mã nguồn · HelpCenterActivity, MainActivity, ProfileFragment  
Bố cục · activity_help_center, activity_main

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Trung tâm trợ giúp | 6 | Nhiều khối văn bản nối tiếp nhau | Chỉ mục theo câu hỏi và mở từng chủ đề. |
| Tiêu chuẩn du lịch bền vững | 6 | Thuật ngữ GSTC khó hiểu với khách mới | Một câu giải thích, sau đó mở tiêu chí chi tiết. |
| Tài liệu ngoại tuyến | 6 | Khó biết độ mới của quy định | Ghi bản lưu và cho tải lại khi có mạng. |
| Hủy và tra cứu đơn từ trợ giúp | 6 | Tra cứu và xem chính sách là hai tác vụ | Tách xem điều kiện với mở đơn cần trợ giúp. |
| Quy tắc cộng đồng | 6 | Bài dài, tải lỗi cần thử lại | Đề mục có thể mở rộng, đường đến báo cáo bài cụ thể. |
| Liên hệ qua ứng dụng gọi điện | 6 | Rời ứng dụng bất ngờ | Ghi số điện thoại và động từ Mở trình gọi, xử lý máy thiếu ứng dụng. |
| Chế độ sáng | 7 | Xanh rừng và kem cũ lệch CSS web | Dùng nền mint và xanh chính thức, thống nhất màu hành động. |
| Chế độ tối | 6 | Một số lớp ảnh, nút và tiêu đề gán màu cố định | Nền slate, xanh sáng theo website, rà chữ trên ảnh theo từng nền. |
| Theo hệ thống và đổi chủ đề | 7 | Dựng lại giao diện có thể mất bản nháp | Giữ trạng thái, cho chuyển chủ đề mà không lặp luồng mở app. |
| Bàn phím, chọn ngày và giờ hệ thống | 6 | Trường dài hoặc nút cuối có thể bị che | Cuộn đến trường đang nhập, giữ CTA trên bàn phím, tôn trọng kiểu giờ thiết bị. |
| Thông báo ngắn, hộp lỗi và thao tác lại | 5 | Toast ngắn dùng cho cả lỗi cần quyết định | Lỗi cần xử lý nằm cố định, tin thành công nhẹ, thao tác lại có nhãn. |
| Chuyển ứng dụng ngoài và quay lại | 6 | Người dùng có thể mất điểm đang xem | Nêu nơi sẽ mở, giữ tình trạng cũ và đồng bộ sau khi quay lại. |

## 23. Trạng thái dùng chung và nhánh ít gặp

Mã nguồn · MainActivity, Motion, ListFeedback, ExploreFilters  
Bố cục · activity_main, item_simple_row

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Dòng danh sách cũ | 5 | Có mẫu tiêu đề, mô tả, hành động nhưng chưa tìm thấy đường gọi trực tiếp | Không đưa thêm biến thể mới, chỉ dùng lại khi cùng loại dữ liệu. |
| Trở lại từ trình chọn hay hộp thoại | 6 | Có thể mất tiêu điểm sau khi đóng bảng | Đưa tiêu điểm về chính nút đã mở và giữ nội dung trước đó. |
| Chuyển từ thẻ sang trang chi tiết | 7 | Ảnh ban đầu có thể chưa sẵn sàng | Chuyển ảnh chung khi đã tải, nếu thiếu ảnh thì hiện nội dung ngay. |
| Thiết lập giảm chuyển động | 6 | Một số chuyển động tùy chỉnh vẫn tách khỏi thiết lập hệ thống | Tôn trọng giảm chuyển động, dùng màu và chữ để báo trạng thái cuối. |
| Ảnh đại diện không có nguồn | 5 | Logo thay người dùng dễ nhầm là kênh chính thức | Dùng chữ cái đầu hoặc hình người trung tính, chỉ dùng logo cho kênh GreenSteps. |
| Kết nối chậm quá thời gian | 5 | Chỉ có spinner nên người dùng không biết việc còn chạy không | Thông báo đang chờ sau vài giây, hủy được tác vụ đọc, giữ nguyên thao tác ghi đang đối soát. |

## 24. Các chuyển tiếp tải và phản hồi chi tiết

Mã nguồn · HomeFragment, CommunityFragment, CommunityActivity, CommunityPostDetailActivity, BookingDetailActivity, ScheduleEditorActivity, WalletActivity, AccountSecurityActivity, HelpCenterActivity, TransportActivity, NotificationsActivity, ItineraryFragment  
Bố cục · view_catalog_placeholder, bottom_sheet_comments, bottom_sheet_post, item_session, item_wallet_tx

| Hiển thị | Điểm | Vướng mắc | Hướng xử lý |
|---|---|---|---|
| Đang tải danh sách địa danh | 6 | Địa danh cục bộ và dữ liệu mạng xuất hiện ở thời điểm khác nhau | Giữ thứ tự tên khi bổ sung, tránh đổi mục trong khi chọn. |
| Đồng bộ tim đã lưu | 5 | Tim rỗng trước khi nhận dữ liệu dễ bị nhầm là đã bỏ lưu | Giữ trạng thái đã biết và khóa mục đang đồng bộ. |
| Chờ ảnh bài và avatar | 6 | Avatar và ảnh có hai tốc độ nạp | Dự trữ đúng khung ảnh, dùng avatar trung tính khi không có nguồn. |
| Tải chủ đề nổi bật | 5 | Chưa thấy phản hồi ngay sau khi chạm | Nút chủ đề báo đang xử lý và chỉ mở một danh sách. |
| Tải bài đã lưu theo mã | 5 | Hàng rỗng kéo dài có vẻ như bài đã bị xóa | Đặt khung chờ theo hàng, phân biệt bài riêng tư và mất mạng. |
| Tải thử thách | 5 | Chưa biết thử thách đã hết hay chưa nạp | Khung thông tin nhiệm vụ, chỉ hiện chưa có khi nhận phản hồi. |
| Tải bảng xếp hạng | 5 | Điểm đến sau nội dung có thể làm bố cục nhảy | Chừa ba dòng đầu và làm mới độc lập. |
| Lỗi bảng xếp hạng | 5 | Lỗi hạng có thể lấn điều kiện tham gia | Giữ nhiệm vụ và chỉ cho thử lại bảng điểm. |
| Chờ gửi bài hoặc bình luận dài | 6 | Có thể đóng bảng khi chưa rõ kết quả | Giữ bản nháp cục bộ và ghi trạng thái từng nội dung. |
| Đang ghi nhận báo cáo | 6 | Thiếu chỉ báo nhận yêu cầu | Khóa nút vừa gửi, cho biết nội dung đang được xử lý. |
| Đang lấy lịch sử đổi lịch | 5 | Ngày gốc và yêu cầu đổi xuất hiện không cùng lúc | Tách tiến trình của lịch sử, không khóa đọc đơn. |
| Đang tải chặng giữa hai điểm | 5 | Màn bản đồ chưa thể hiện rõ đang tính | Hàng trạng thái có tên chặng, giữ các ghim. |
| Đang tính đường nhiều điểm | 5 | Người dùng dễ chọn thêm khi đang tính | Đánh dấu tuyến đang tính và bỏ kết quả cũ về muộn. |
| Đang lấy thông tin của ghim | 6 | Tên và giờ mở cửa có thể trả về không cùng lúc | Luôn giữ tên ghim đang chọn, chỉ nạp phần còn thiếu. |
| Đang lưu điểm dừng mới | 6 | Phản hồi thêm tại chỗ và lưu lên máy chủ dễ lẫn | Dấu chờ nhỏ tại điểm, cho xử lý lỗi ngay ở hàng. |
| Đang tải lịch sử ví | 5 | Số dư có thể về trước danh sách | Khung chờ lịch sử độc lập, không coi đang tải là chưa giao dịch. |
| Đang đọc phiên đăng nhập | 5 | Số lượng tổng và danh sách có thể khác thời điểm | Khung chờ phiên riêng và làm mới khi thu hồi. |
| Đang gửi mã đổi email | 6 | Dễ nhấn lại khi chưa nhận thư | Khóa nút trong lúc gửi, thông báo địa chỉ nhận sau thành công. |
| Đang tải tiêu chuẩn du lịch | 6 | Đoạn văn cập nhật sau khi đọc có thể làm dịch vị trí | Giữ tài liệu cũ đến khi phần mới sẵn sàng. |
| Đang tải quy tắc cộng đồng | 6 | Lỗi một mục ảnh hưởng cảm giác toàn trang | Tiến trình và thử lại riêng theo chủ đề. |
| Đang lấy tình trạng vé xe | 5 | Tab cá nhân có thể về sau chuyến và xe thuê | Chỉ cập nhật tab đang xem và nhãn tải của vé. |
| Đang đánh dấu đã đọc | 6 | Thao tác nhiều dòng có thể cập nhật không đều | Nhãn bận trên nút chung, giữ trạng thái cũ nếu lỗi. |
| Khách chuyển thành thành viên sau đăng nhập | 6 | Màn hình có thể dựng lại khi phiên đổi | Giữ tab nguồn và khôi phục việc dang dở nếu còn phù hợp. |

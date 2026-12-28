# GreenSteps Travel Agent – đặc tả nghiệp vụ và tiêu chí nghiệm thu (28/12/2026)

## Mục tiêu sản phẩm
AI là tác nhân sử dụng chức năng thật trong GreenSteps theo yêu cầu bằng hội thoại, không phải tập hợp câu trả lời cố định. AI nhận biết cơ hội hỗ trợ khi khách tạo/chỉnh lịch. Chỉ sử dụng quyền của khách hiện tại, không cấp quyền quản trị, không gọi giao dịch bất hợp pháp hoặc tự bỏ qua bước xác nhận. Giữ toàn bộ chức năng cũ, khách chưa đăng nhập vẫn có luồng thanh toán khách được hỗ trợ. Dữ liệu demo được gắn nhãn; nghiệp vụ có thể chuyển sang dữ liệu thật. Chưa mở thanh toán hay deploy production.

## 1. Bề mặt tương tác
- Trợ lý AI đang có: cuộc trò chuyện chữ và điều khiển bằng giọng nói theo lượt; transcript sửa được, khách bấm gửi. Giao diện hiển thị tiến trình thực hiện, kết quả có thể mở bằng màn hình thật. Không gắn nhãn cuộc gọi realtime nếu chỉ hỗ trợ nhận dạng và phát âm.
- Trình tạo/chỉnh lịch đang có: AI gợi ý ngay trong ngữ cảnh bản lịch hiện tại; một vùng gợi ý nhỏ không modal, không thêm nút AI chung trùng lặp. Nếu không có dữ liệu đủ, không hiện gợi ý giả. Khách xem, bỏ qua, truy cập công cụ/ô chat hiện có. Các đề xuất đổi lịch cần bản xem trước rõ, xác nhận, hoàn tác.
- Chuyến đã lưu: phần đồng hành trong Tổng quan/Đang du lịch; ngữ cảnh khác nhau theo chuyến. Hiển thị gợi ý dựa trên ngày/giờ/tiến độ đã xác nhận; không tự theo dõi GPS nền. Chat chung vẫn độc lập. Không gửi thông tin riêng sang AI cho đến khi khách chủ động đồng ý; dữ liệu có thể được thu hồi.
- Không tạo thêm màn chung hoặc đổi navigation/branding nếu không cần thiết.

## 2. Cơ chế thực thi
1. Mỗi lượt nhập gắn phạm vi guest/account, trip đang chọn nếu có, phiên bản draft và nguồn dữ liệu đã cho phép. Chỉ dùng tối thiểu nội dung cần thiết, không chuyển token, email, số điện thoại, mã vé, mã thanh toán, địa chỉ chi tiết hay nhật ký riêng cho model.
2. Model Gemini hiện hữu phải hiểu yêu cầu tự do và đề xuất bản kế hoạch có cấu trúc. Không được thực thi câu lệnh tùy ý, URL tự do hoặc mã JavaScript do model trả về.
3. Ứng dụng/backend kiểm tra schema theo danh mục năng lực thật (action, tham số, phạm vi, trạng thái, quyền, mức rủi ro, điều kiện).
4. Tra cứu và mở màn hình hợp lệ có thể thực hiện theo yêu cầu rõ ràng. Thay đổi dữ liệu đi qua quy trình hiện hữu, xem trước và xác nhận; thanh toán/xóa/hủy/hoàn tiền vẫn có xác thực và bước xác nhận chính thức.
5. Sau mỗi bước, đọc kết quả thật, cập nhật trạng thái kế hoạch. Không báo thành công nếu chưa có kết quả. Nếu thất bại, dừng những bước phụ thuộc, giữ dữ liệu đã lưu và cho chọn thử lại/điều chỉnh/dừng.
6. Lịch chỉnh sửa lấy bản mới nhất và kiểm tra revision/fingerprint, không dùng đề xuất cũ đè lên thay đổi. Loại bỏ gợi ý quá hạn.
7. Ngoại tuyến: các phép kiểm tra thời gian và dữ liệu cục bộ có thể dùng; không giả câu trả lời AI hoặc giả tồn kho. Khi có mạng, làm mới rồi đề nghị thực hiện lại.
8. Sự chủ động không thay thế hội thoại: chỉ dựa trên điều kiện cụ thể, không lặp, khách bỏ qua được, không popup bắt buộc hay tự gửi lệnh thầm.

## 3. Ma trận tình huống – phạm vi khách du lịch
| Nhóm | Tình huống | Nhánh xử lý chính / phụ / lỗi |
|---|---|---|
| Hội thoại | Yêu cầu rõ ràng, một tác vụ | Model phân tích; registry kiểm tra; thực thi UI/tool tương ứng; kết quả thật. |
| Hội thoại | Yêu cầu mơ hồ / thiếu ngày, giá, số người | Hỏi đúng dữ kiện thiếu; không tự đặt giá/ngày. Có thể đưa lựa chọn an toàn. |
| Hội thoại | Nhiều tác vụ liên tiếp | Kế hoạch có thứ tự và kết quả từng bước; bước phụ thuộc chỉ chạy khi điều kiện trước đạt. |
| Hội thoại | Khách đổi ý / ngắt / quay lại | Dừng việc chưa thực hiện; giữ trạng thái đã lưu; không giả hoàn tác giao dịch ngoài hệ thống. |
| Hội thoại | Tin nhắn có mã vé, token, dữ liệu người khác | Lọc dữ liệu nhạy cảm; không tìm bằng mã đơn đơn độc; chuyển luồng xác minh chính thức. |
| Hội thoại | Model trả JSON sai hoặc action lạ | Reject kế hoạch; trả lời trung thực, không tự chuyển URL, không arbitrarily execute. |
| Hội thoại | Gemini lỗi, hạn mức hết, không mạng | Báo không thể gọi model; hướng dẫn thủ công hoặc dùng tri thức quy tắc đã xác minh, ghi rõ nguồn. |
| Hội thoại | Nhận dạng giọng nói lỗi hoặc bị từ chối | Không tự gửi gì; giữ text input. Phát âm chỉ theo thao tác rõ của khách, không phát riêng tư dưới nền. |
| Khám phá | 'Tìm khách sạn dưới 1 triệu ở Đà Lạt' | Dùng catalog thật; loại không rõ đơn vị/giá; phân biệt hiển thị tham khảo và giá quote theo ngày. |
| Khám phá | Không kết quả / nhiều kết quả | Giãn bộ lọc theo lựa chọn; không bịa dịch vụ; khách so sánh và mở chi tiết. |
| Khám phá | 'Mở bản đồ/địa điểm này' | Chỉ dùng địa điểm đã định danh/được chọn; không tự xin GPS. Không tự gửi vị trí ra ngoài. |
| Lịch mới | Khách chưa có draft | Tạo nháp qua luồng hiện hữu; ngày/đích/độ dài phải rõ; xem trước trước khi lưu. |
| Lịch mẫu | Khách chọn tour mẫu | Sao dùng bản nháp được phép; không sửa template nguồn hoặc tự đặt tour. |
| Chỉnh lịch | Khách thêm/xóa/sửa một điểm | Kiểm tra ID/ngày/quyền; so sánh phiên bản; xem trước; dùng thao tác hiện có. |
| Chỉnh lịch | Khách sửa nhiều điểm/đổi toàn bộ | Hiển thị điểm thêm/xóa/đổi giờ, giá ước tính, ảnh hưởng tuyến; giữ ID cũ ở chỗ không đổi; không xóa điểm đã đặt. |
| Chỉnh lịch | Khoảng trống đủ rõ | Gợi ý thụ động tại ngày đang chỉnh; giờ/duration phải có. Bấm công cụ tìm gợi ý; không tự địa chỉ hoặc giá. |
| Chỉnh lịch | Chồng giờ / lịch không có tọa độ | Báo đúng vấn đề; không vẽ tuyến giả; dữ liệu không rõ thì không suy diễn. |
| Chỉnh lịch | Khách kéo thả / tự đổi giờ trong khi AI chuẩn bị | Đề xuất cũ hết hiệu lực; làm mới và cho khách xem lại nếu cần. |
| Chỉnh lịch | Có đặt chỗ cố định / quyền xem | Không tự di chuyển, xóa hoặc ghi; gợi ý chỉ xem; chuyển luồng chính thức nếu cần đổi đặt chỗ. |
| Cộng tác | Hai thành viên cùng sửa / mất quyền | Kiểm tra revision và quyền mới trước ghi; giữ thay đổi riêng, báo xung đột thật; không ghi đè. |
| Yêu thích | Khách muốn mở danh sách / lưu sản phẩm | Dùng đúng loại/id đã tìm được; guest/account cách ly. Mở danh sách có thể tự động; thay đổi lưu đi qua luồng đã triển khai. |
| Đặt chỗ | Khách yêu cầu đặt, không login | Tìm đúng dịch vụ ngày/số người; dùng quote và tồn kho server; đưa vào màn checkout khách hiện hữu. |
| Đặt chỗ | Hết chỗ / đổi giá | Không dùng giá cũ; đề xuất phương án mới, khách xác nhận. |
| Thanh toán | 'Thanh toán đi' / callback lặp | Không tự thu tiền bằng model; checkout chính thức và xác nhận, server đối soát; không giả thành công. |
| Hậu mãi | Hỏi đơn của tôi / khách không account | Mở danh sách authorized hoặc guest lookup đã xác minh; không lộ mã/tiết lộ người khác. |
| Hậu mãi | Đổi lịch / hủy / hoàn tiền | Hiện điều kiện và bước chính thức, xác nhận; không tự ra quyết định thay server/provider. |
| Chuyến đi | 'Hôm nay đi đâu?' | Đúng trip đang chọn, ngày/giờ theo timezone, trạng thái hoàn thành thật; không giả GPS. |
| Chuyến đi | Trễ giờ hoặc thiếu dữ liệu | Chỉ gợi ý nếu có giờ thật; không biết thì báo; mở lịch/công cụ để khách điều chỉnh. |
| Chuyến đi | Đổi sang chuyến khác / khách đăng xuất | Tách scope/session và consent, kiểm tra lại quyền; không đem nội dung chuyến cũ sang chuyến mới. |
| Vật dụng | Checklist, tài liệu, nhật ký, chi tiêu | Mở đúng workspace; dữ liệu riêng mặc định không gửi model; hành động ghi phải được triển khai và xác nhận rõ. |
| Giới thiệu | Vouchers, 360, cộng đồng, hồ sơ | Điều hướng chức năng hiện có; không tự đăng bài, gửi lời mời, cấp thưởng hoặc sửa hồ sơ. |
| Mất mạng | Local itinerary có sẵn | Xem lịch, kiểm tra thời gian, mở dữ liệu offline; live catalog/LLM/quote báo không có kết nối. |

## 4. Các mức hoàn thành cần ghi rõ khi báo cáo
A. Điều hướng/thao tác screen có thật và đã kiểm thử; B. đọc dữ liệu thật; C. đề xuất thay đổi có preview + xác nhận qua quy trình hiện có; D. thao tác ghi trực tiếp đã có kiểm tra quyền/revision/idempotency; E. chưa được nối hoặc chưa kiểm thử. Không đánh đồng A với D. Không mô tả đạt "toàn quyền ứng dụng" nếu chỉ một số năng lực đã tích hợp. Mọi mô hình hỗ trợ nghiệp vụ vẫn chạy dưới quyền khách hiện tại.

## 5. Kế hoạch nghiệm thu và quay video
- Mock protocol: câu tự do, thiếu tham số, trộn tác vụ, model trả action ngoài registry, dữ liệu nhạy cảm, sai scope, guest, hủy/retry/no network, preview không tự ghi.
- Gemini thật: tối thiểu một câu tổng hợp dùng dữ liệu hoàn toàn giả, dùng API đã cấu hình, không thanh toán/không deploy; ghi tên model và kết quả/giới hạn. Phân biệt kết quả này với fixture.
- Android: mở chức năng liên quan qua hội thoại; tạo/chỉnh lịch có thẻ gợi ý riêng; lưu/chọn bỏ qua; giữ core; lời nói theo lượt nếu thiết bị có nhận dạng/TTS. Dùng bản staging và dữ liệu giả.
- Hiệu năng VFX/Map: chạy lại các hồi quy bị nghẽn máy ảo, không coi timeout là pass; lưu APK cũ nếu chưa xác minh.
- Video màn hình Android thật, tiếng Việt, ghi rõ demo dữ liệu mô phỏng và nếu cảnh nào là mô hình Gemini thật/fixture; không lộ key/tài khoản. Gửi APK đủ kiểm chứng, video và báo cáo, không gắn nhãn commercial-ready khi chưa chạy production.

# GreenSteps Mobile — Đối chiếu kỹ thuật Android

Mốc kiểm chứng: 03:32, 28/12/2026. Đối chiếu 13 bộ slide Android và tài liệu thực hành Mobile Commerce Development (121 trang, 23 mô-đun). Đây là bảng tự đánh giá, **không phải thang điểm chính thức của giảng viên**. Dữ liệu thử là mô phỏng, nghiệp vụ không được đi tắt để lấy điểm.

| Kiến thức thực hành | Minh chứng trong GreenSteps | Giới hạn |
|---|---|---|
| 1–7. Android, UI, layout, sự kiện, thông báo, view nâng cao | Màn native, RecyclerView, danh sách/lọc, hộp thoại, thông báo nhắc lịch | Đã chạy staging; không coi tất cả bài tập là bắt buộc. |
| 8. Đa ngôn ngữ | strings_compass.xml và values-en của La bàn | Đã thử tài nguyên VN/EN; chưa dịch toàn app. |
| 9. Activity/Intent | Chi tiết dịch vụ, sửa lịch, chỉ đường, chia sẻ PDF/ICS | Luồng quay lại giữ dữ liệu. |
| 10. Assets/preferences | JSON checklist offline, lựa chọn theme, yêu thích và trạng thái cục bộ | Đã thử đọc mẫu mất mạng. |
| 11. Menu/tìm kiếm | Tìm dịch vụ, lọc, lưu truy vấn chủ động, công cụ điểm dừng | Không tự thu lịch sử tìm kiếm. |
| 12. Fragment | Các tab chính và điều hướng | Thử nhấn nhanh, chọn lại và quay lại. |
| 13. Animation | Sáu theme động, ánh sáng nhấn nút nhiều lớp, sóng/bọt và lá chuyển trang | Clip quay thật; còn giật trên máy ảo, không khẳng định 60 FPS. |
| 14. Data Binding | activity_compass.xml có biến state; ActivityCompassBinding do AGP sinh thật | Song song ViewBinding; không đánh đồng hai kỹ thuật. |
| 15. SQLite | Sổ chi thêm/xem/sửa/xóa mềm, giao dịch DB và chuyển đổi dữ liệu cũ | Kiểm thử SQLite thật khi mất mạng, biểu đồ ngân sách. |
| 16. Content Provider | FileProvider chia sẻ PDF/ICS chỉ đọc, phạm vi quyền rõ | PDF mặc định không đưa vé, tiền, ghi chú riêng. |
| 17. Đa luồng | Giải mã ảnh/VFX và mạng ngoài luồng UI; hủy tác vụ khi rời màn | Đã đo FrameMetrics, còn cần kiểm tra thiết bị thật. |
| 18. Service/Broadcast Receiver | Nhắc lịch, trạng thái kết nối, widget Android tùy chọn | Widget không polling, không hiển thị nội dung tài khoản. |
| 19. Internet | Retrofit/HTTPS, dự báo theo điểm đã chọn | Dự báo staging mô phỏng; gọi thật cần đồng ý gửi tọa độ gần đúng; bản thương mại cần cấu hình. |
| 20. Maps | Google Maps native, tuyến, vị trí, kết quả, bán kính và Circle | Route/bán kính fixture đã thử; Circle có khóa Maps thật chưa kiểm tra trong staging. |
| 21. Sensor | La bàn từ trường, rotation vector, dự phòng gia tốc kế + từ kế, thiếu tín hiệu và vòng đời | Máy ảo không thay thế cảm biến điện thoại thật. |
| 22. AdMob | Chưa tích hợp quảng cáo | Không thêm quảng cáo chỉ để đủ mô-đun. |
| 23. Google Play | Có APK debug/staging và kiểm thử | Chưa phát hành Play hay giao dịch production. |

## Trình diễn bảo vệ
1. Khách chưa đăng nhập: khám phá, tạo và sửa lịch.
2. Chuyến đi: checklist Assets, sổ chi SQLite CRUD và chia sẻ PDF FileProvider khi mất mạng.
3. Bản đồ: kết quả, đường đi, bán kính, la bàn, quay lại giữ tuyến.
4. Dự báo tại điểm dừng: bước đồng ý, nói rõ dữ liệu QA là mô phỏng.
5. Clip VFX thật, chế độ giảm chuyển động và chống xung đột thao tác.
6. Báo cáo kiểm thử, nêu giới hạn và không biến dữ liệu mẫu thành giao dịch thật.

Mốc 03:32: 394/394 unit, 13/13 ca Android staging qua hồi quy. Tái kiểm chứng: `scripts/run-staging-regression.ps1 -MeasureMotion`. Nhật ký chi tiết ở FEATURE_EXPANSION_STATUS.md và STAGING-AND-PERFORMANCE.md. Số ca kiểm thử không bảo đảm không còn lỗi và không phải điểm của giảng viên.

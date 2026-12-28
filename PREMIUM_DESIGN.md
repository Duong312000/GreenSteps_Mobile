# GreenSteps — giao diện premium và cinematic VFX

## Thiết kế
- Xanh rừng sâu, nền ngà, sage và điểm vàng ấm; chủ thể ưu tiên ảnh thật và typography. Dark mode cùng hệ màu.
- Home: ảnh nền được render toàn viewport, thanh tìm kiếm và shortcut trên lớp cảnh, danh mục dưới như một tấm trang biên tập.
- Sản phẩm: ảnh 1:1 không mái vòm; góc nhẹ; đánh giá, tên và giá theo thứ tự ưu tiên. Chi tiết: ảnh full-bleed, ít viền hộp, CTA chính rõ.
- Tour: timeline phẳng hơn, lớp kéo phủ Google Maps và sticky checkout giữ hành vi cũ. Map padding được cập nhật theo bước nhỏ khi kéo.

## VFX
- Android 13+: AGSL RuntimeShader pha ảnh thật với haze nhiều lớp, tia sáng, bloom chọn vùng sáng, particle, dao động phản chiếu ở cảnh có nước, và crossfade mềm theo địa điểm.
- Nền cinematic ở splash, đăng nhập và khám phá; logo có particle convergence ngắn. Các nút hành động chính có hiệu ứng ánh sáng lan từ điểm chạm. Không nhúng game engine hay dựng thế giới địa hình trùng Google Maps.
- Android cũ/surface không hỗ trợ GPU có compositor ảnh tương thích. Tuân thủ cài đặt chuyển động nền, hệ thống giảm chuyển động, TalkBack và chế độ tiết kiệm pin; khi nền bị che hoặc mất focus thì không render liên tục.
- Shader giới hạn khoảng 30 khung hình/giây; home cắt phần đã bị feed che để giảm overdraw.

## Kiểm tra
- Gradle testDebugUnitTest assembleDebug: 128/128 test đạt, APK cài trên emulator.
- Log Android xác nhận RuntimeShader thực sự render; đo 5 giây trong lobby: 155 frame (~31 fps); 90th percentile 20ms (không phải cam kết FPS trên thiết bị thật).
- Đã mở danh mục/trang chi tiết tour, nút tự chỉnh lịch, Google Maps thật, kéo tấm lịch lên/xuống và không tác động đặt chỗ. Nội dung/khóa API không đưa vào media preview.
- Đây là hiệu ứng giao diện GPU chất lượng điện ảnh, không phải môi trường 3D hoàn chỉnh. Cần kiểm tra thêm trên thiết bị vật lý cấu hình khác nhau.

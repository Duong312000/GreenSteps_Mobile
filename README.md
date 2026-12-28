# GreenSteps Travel Mobile (Android)

Ứng dụng Thương mại Di động Android (phân hệ Khách hàng) kế thừa từ nền tảng Web **GreenSteps Travel** (`Duong312000/GreenSteps2.0`).

## Thông số kỹ thuật
- **Ngôn ngữ & UI:** Java 17, XML Layout + ViewBinding, Material 3 (`minSdk 24` / Android 7.0+, `targetSdk 35`, `compileSdk 37`).
- **Kết nối API:** Retrofit 2 + OkHttp (`https://greensteps-backend.vercel.app/api/`), tự động gắn `Bearer JWT` và `Idempotency-Key`.
- **Lưu trữ cục bộ & Ngoại tuyến:** `SharedPreferences` (`SessionManager`), `SQLiteOpenHelper` (`GreenStepsDbHelper`), `BroadcastReceiver` (`NetworkMonitorReceiver`).
- **Hình ảnh & Bản đồ:** `Glide`, `OSMDroid` (OpenStreetMap native).
- **Thanh toán an toàn:** SePay Hosted Checkout (`POST /api/payments/sepay/create`) kết hợp Polling trạng thái IPN (`GET /api/payments/sepay/status/:bookingId`) và `BookingStateMachine`.

## Kiểm thử & Đóng gói
- Chạy Unit Test + Build APK Debug:
  `.\gradlew.bat test assembleDebug`
  File đầu ra: `app/build/outputs/apk/debug/app-debug.apk`
- Đóng gói Android App Bundle (`.aab`) phát hành Google Play:
  `.\gradlew.bat bundleRelease`
  File đầu ra: `app/build/outputs/bundle/release/app-release.aab`
## Cấu hình ký bản phát hành
- Không lưu mật khẩu hoặc khóa ký trong Git. Khi dùng keystore phát hành cục bộ, đặt các biến môi trường `GREENSTEPS_STORE_PASS`, `GREENSTEPS_KEY_ALIAS`, `GREENSTEPS_KEY_PASS` trước khi chạy Gradle.
- Không commit `local.properties`, `keystore.properties`, file keystore, khóa Maps hoặc cấu hình môi trường.

## AI và môi trường kiểm thử
- Xem `AI_AGENT_USE_CASES_20261228.md` và `STAGING-AND-PERFORMANCE.md`. Bản Android hỗ trợ AI Agent theo ngữ cảnh chuyến đi; tính năng mới cần backend tương thích. Staging mặc định không kết nối backend production.

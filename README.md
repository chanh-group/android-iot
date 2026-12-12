# android-iot

Ứng dụng Android native (**Kotlin + Jetpack Compose + Material 3**) cho hệ thống **IoT giám sát, cảnh báo và điều khiển kho lương thực**, tích hợp trực tiếp với `backend-iot` (Bun, ElysiaJS, Drizzle ORM, PostgreSQL, Mosquitto MQTT, Bun native WebSocket và FCM).

---

## Tính năng đã triển khai

- **Xác thực Native Bearer Session**
  - Đăng nhập qua `POST /api/auth/native/login`, khôi phục phiên qua `GET /api/auth/me`, đăng xuất qua `POST /api/auth/native/logout`.
  - Lưu token mã hóa AES256-GCM bằng `EncryptedSharedPreferences` (`Android Keystore`); tự động gỡ `Origin`/`Cookie`, gắn `Content-Type: application/json` cho mọi mutation và xử lý `401` tự động quay về màn hình đăng nhập.
  - Cấu hình linh hoạt **Server URL** ngay trên màn hình đăng nhập (mặc định `http://10.0.2.2:3000` cho Android Emulator).
- **Giám sát Kho (Nodes Dashboard)**
  - Danh sách kho được phân quyền theo tài khoản (`GET /api/nodes`), pull-to-refresh, hiển thị nhiệt độ, độ ẩm không khí, khí/khói (MQ-2), trạng thái quạt/buzzer, chế độ, `sensorOk`, và badge `freshness` (`fresh` / `stale` / `unknown` / `no_telemetry`).
  - Định dạng thời gian địa phương + thời gian tương đối (`TimeFormatter`).
- **Realtime WebSocket (`/ws/native`)**
  - Tự động kết nối khi app ở foreground (`ON_START`), ngắt kết nối khi vào background (`ON_STOP`), reconnect theo exponential backoff (`1s → 30s`) và tự động resync qua REST khi nối lại.
- **Chi tiết Kho & Mock Ping E2E**
  - Số liệu mới nhất (`GET /api/nodes/:id/latest`) + biểu đồ đường lịch sử Compose Canvas (`GET /api/nodes/:id/readings` theo `1 giờ` / `24 giờ` / `7 ngày`, hỗ trợ phân trang `next_cursor`) kèm đường tham chiếu ngưỡng (`80%`/`70%` độ ẩm, `45°C`, `1500` gas).
  - Gửi lệnh kiểm tra kết nối **Mock Ping** (`POST /api/nodes/:id/commands` → polling `GET /api/nodes/:id/commands/:commandId`), hiển thị tách biệt `publish_status` (Broker PUBACK) và `result` (`pending` / `pong` / `unknown` sau deadline 30s).
- **Lịch sử Cảnh báo & Xác nhận (Alerts)**
  - Lọc theo trạng thái (`Tất cả` / `Đang mở` / `Đã xác nhận` / `Đã hồi phục`) và theo từng kho (`node_id`), phân trang `next_cursor`, pull-to-refresh.
  - Nút **Xác nhận (ACK)** (`PATCH /api/alerts/:id/ack`) cho tài khoản `admin` hoặc `write`, xử lý `409 Conflict` khi cảnh báo đã tự hồi phục.
- **Push Notification (FCM) & Deep Link**
  - Đăng ký/hủy thiết bị với `POST /api/push/devices` và `DELETE /api/push/devices/:device_id` theo `device_id` UUID ổn định.
  - `GranaryFirebaseMessagingService` tạo Notification Channel `granary_alerts` (`IMPORTANCE_HIGH`), mở thẳng tab **Cảnh báo** kèm REST resync khi bấm thông báo.
- **Quản trị Hệ thống (chỉ `admin`)**
  - Màn hình **Admin** truy cập từ tab **Cài đặt**: thêm kho (`POST /api/nodes`), bật/tắt trạng thái kho (`PATCH /api/nodes/:id`), xem danh sách tài khoản kèm quyền (`GET /api/users`), tạo tài khoản con (`POST /api/users`), cấp/thu hồi quyền node (`read`/`write`) và khóa tài khoản.

---

## Cấu trúc thư mục chính

```text
android-iot/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/chanhgroup/granaryiot/
│       │   ├── core/
│       │   │   ├── network/        # NativeAuthInterceptor, OkHttpRealtimeClient (/ws/native)
│       │   │   ├── push/           # PushRegistrationManager, GranaryFirebaseMessagingService, AlertNotificationHelper
│       │   │   ├── storage/        # EncryptedSessionStorage (Bearer token & device_id)
│       │   │   └── time/           # TimeFormatter (UTC -> giờ địa phương & tương đối)
│       │   ├── data/
│       │   │   ├── model/          # ApiModels, RealtimeModels
│       │   │   ├── remote/         # GranaryApiClient (OkHttp + Kotlinx Serialization)
│       │   │   └── repository/     # GranaryRepository
│       │   ├── ui/
│       │   │   ├── admin/          # AdminScreen, AdminViewModel
│       │   │   ├── alerts/         # AlertsScreen, AlertsViewModel
│       │   │   ├── components/     # TelemetryLineChart
│       │   │   ├── login/          # LoginScreen, LoginViewModel
│       │   │   ├── nodedetail/     # NodeDetailScreen, NodeDetailViewModel
│       │   │   ├── nodes/          # NodesScreen, NodesViewModel
│       │   │   ├── settings/       # SettingsScreen
│       │   │   └── theme/          # Material 3 Theme
│       │   ├── AppContainer.kt
│       │   └── MainActivity.kt
│       ├── debug/res/xml/          # Cho phép HTTP/WS LAN trong bản Debug
│       └── test/java/...           # Unit tests & MockWebServer tests
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
└── tools/local-dev/
    ├── compose.local.yaml          # Mở port 3000 & MQTT ra 127.0.0.1 khi chạy Docker local
    ├── mock-node.ts                # Giả lập ESP32 gửi telemetry 10s & phản hồi ping/pong
    └── smoke-e2e.ts                # Kiểm thử tự động REST + MQTT + Native WS
```

---

## Yêu cầu môi trường & Build Android

- **Android Studio:** Khuyên dùng bản hỗ trợ AGP `8.7.3`, Kotlin `2.1.0`, `compileSdk = 36`, `minSdk = 26`.
- **JDK:** Java 17 / Android Studio JBR (`21`).

```powershell
# Chạy unit tests (JUnit + MockWebServer)
.\gradlew.bat testDebugUnitTest

# Build file Debug APK (app/build/outputs/apk/debug/app-debug.apk)
.\gradlew.bat assembleDebug

# Build file Release APK có R8 minify (app/build/outputs/apk/release/app-release-unsigned.apk)
.\gradlew.bat assembleRelease
```

CI tự động qua GitHub Actions (`.github/workflows/android-ci.yml`) chạy `testDebugUnitTest` và `assembleDebug` trên mỗi Pull Request.

---

## Chạy thử nghiệm Local với `backend-iot` & Mock Node

Yêu cầu thư mục `backend-iot/` nằm ngang hàng với `android-iot/`, đã cấu hình `backend-iot/.env` và `backend-iot/docker/mosquitto/password_file` (không commit các file mật khẩu).

```powershell
# 1. Khởi chạy PostgreSQL, Mosquitto và Backend bằng Docker Compose
cd ..\backend-iot
docker compose -f compose.yaml -f ..\android-iot\tools\local-dev\compose.local.yaml up -d

# 2. Cài dependency cho mock node & chạy smoke test E2E
cd ..\android-iot\tools\local-dev
bun install
bun run smoke-e2e

# 3. Chạy mock ESP32 node giả lập liên tục (chu kỳ 10s + phản hồi ping/pong)
bun run mock-node -- --node kho_A_01

# Hoặc chạy chế độ dao động sóng mượt để test biểu đồ lịch sử
bun run mock-node -- --node kho_A_01 --scenario wave
```

### Kết nối từ Emulator vs Điện thoại thật (LAN / Hotspot)
- **Android Emulator:** giữ nguyên Server URL mặc định `http://10.0.2.2:3000`.
- **Điện thoại thật qua Wi-Fi/LAN:**
  - Bản **Debug** (`app/src/debug/res/xml/network_security_config.xml`) cho phép HTTP/WS tới IP LAN cục bộ (ví dụ `http://192.168.1.10:3000`); bản **Release** khóa chặt HTTPS/WSS.
  - Cấu hình `BACKEND_BIND_ADDRESS=<LAN_IP>` và `MQTT_BIND_ADDRESS=<LAN_IP>` trong `backend-iot/.env` (tránh mở `0.0.0.0` ở mạng công cộng) và nhập Server URL tương ứng ở màn hình đăng nhập.

---

## Cấu hình FCM Push Notification (tùy chọn khi test đẩy nền)

1. Tải `google-services.json` từ Firebase Console cho `applicationId = "com.chanhgroup.granaryiot"` và đặt vào `app/google-services.json` (đã nằm trong `.gitignore`, **không commit**).
2. Trong `backend-iot/.env`, cấu hình đồng thời `FCM_PROJECT_ID`, `FCM_TOKEN_ENCRYPTION_KEY` (32 bytes base64url) và Google ADC runtime credentials.
3. Khi chưa có `google-services.json`, Gradle tự bỏ qua plugin `google-services` để app vẫn build APK và chạy toàn bộ REST + WebSocket `/ws/native` bình thường.

---

## Phạm vi chờ thống nhất thêm với nhóm (Firmware & Backend)
- API xem/chỉnh ngưỡng từ xa (`GET/PUT /api/nodes/:id/thresholds`).
- API điều khiển quạt/buzzer thật (`POST /api/nodes/:id/cmd` theo safety contract của firmware).
- Quy tắc cảnh báo mở rộng (`gas_high` kèm warmup MQ-2, `temperature_high`, LWT `status`/`event`).

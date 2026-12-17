# android-iot

Ứng dụng Android native (**Kotlin + Jetpack Compose + Material 3**) cho hệ thống **IoT giám sát, cảnh báo và điều khiển kho lương thực**, tích hợp trực tiếp với backend mới **`chanh-group/iot-new`** và đặc tả **`docs-iot/PROTOCOL.md` (v1.1.0)**.

---

## Tính năng đã triển khai

- **Xác thực Session Bearer (`iot-new`)**
  - Đăng nhập qua `POST /api/auth/login` (`access_token` Bearer), khôi phục phiên qua `GET /api/auth/me`, đăng xuất qua `POST /api/auth/logout` (`204`).
  - Lưu token mã hóa AES256-GCM bằng `EncryptedSharedPreferences` (`Android Keystore`); tự động xử lý `401` quay về màn hình đăng nhập.
  - Quản trị tài khoản, kho và phân quyền được thực hiện trên web **`rbac-iot`**; app Android dành cho tài khoản **`user`** được cấp quyền kho.
  - Cấu hình linh hoạt **Server URL** ngay trên màn hình đăng nhập (mặc định `http://10.0.2.2:3000` cho Emulator).
- **Giám sát Kho (Nodes Dashboard)**
  - Lấy danh sách kho được phân quyền qua `GET /api/access/me/nodes`, kết hợp trạng thái `GET /api/nodes/:nodeId/status` (`Online` / `Offline` qua MQTT Presence LWT) và số liệu telemetry mới nhất.
  - Tự động làm mới qua HTTP polling mỗi **10 giây** (không dùng WebSocket theo kiến trúc mới) + hỗ trợ kéo để làm mới (Pull-to-Refresh).
  - Hiển thị đồng thời **2 cảm biến DHT22**: **Trong kho** (`temperatureC`, `humidityPct`, độ ẩm tuyệt đối `indoorAbsoluteHumidityGm3`) và **Ngoài trời** (`outdoorTemperatureC`, `outdoorHumidityPct`, `outdoorAbsoluteHumidityGm3`).
- **Chi tiết Kho, Biểu đồ, Điều khiển Quạt/LED & Cấu hình chu kỳ**
  - Biểu đồ đường cong mượt (Cubic Bézier + gradient fill) từ `GET /api/nodes/:nodeId/telemetry` theo `1 giờ` / `24 giờ` / `7 ngày` / `28 ngày` (tuân thủ giới hạn tối đa 1 tháng lịch trong 6 tháng gần nhất).
  - Hiển thị rõ trạng thái quạt thông minh `fanStatus` (`idle`, `on_humidity`, `on_temperature`, `blocked_outdoor_humid`, `blocked_outdoor_warm`, `blocked_sensor_fault`, `on_manual`, `off_manual`).
  - Điều khiển qua `POST /api/nodes/:nodeId/commands`: chuyển `Auto` / `Manual` (`setFanMode`), bật/tắt quạt (`setFanMode manual`), bật/tắt đèn LED (`setLed`), và kiểm tra kết nối (`ping`).
  - Cấu hình chu kỳ gửi telemetry **5 – 30 giây** qua `POST /api/nodes/:nodeId/config` (`intervalSec`).
- **Lịch sử Cảnh báo (`GET /api/nodes/:nodeId/alerts`)**
  - Hiển thị đầy đủ 4 loại cảnh báo từ firmware v1.1.0: `temp_high` (≥35°C), `humidity_high` (≥75%), `sensor_fault` (`dht22_in` / `dht22_out`), `sensor_recovered`, kèm bộ lọc theo mức độ (`Vượt ngưỡng` / `Lỗi cảm biến` / `Hồi phục`) và theo từng kho.

---

## Build & Kiểm thử Android

```powershell
# Chạy toàn bộ unit tests (JUnit + MockWebServer)
.\gradlew.bat testDebugUnitTest

# Build Debug APK
.\gradlew.bat assembleDebug

# Build Release APK (R8 minify)
.\gradlew.bat assembleRelease
```

---

## Chạy Mock Node v1.1.0 (`tools/local-dev/mock-node.ts`)

```powershell
cd tools\local-dev
bun install
bun run mock-node.ts --node node-01 --mqtt mqtt://127.0.0.1:1883 --user node-01 --pass <MQTT_PASS> --scenario wave
```

Các kịch bản hỗ trợ: `wave`, `normal`, `temp_high`, `humidity_high`, `outdoor_fault`.

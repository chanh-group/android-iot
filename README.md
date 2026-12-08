# android-iot

Ứng dụng Android native (**Kotlin + Jetpack Compose**) cho hệ thống **IoT giám sát, cảnh báo và điều khiển kho lương thực**, tích hợp trực tiếp với `backend-iot` (Bun/ElysiaJS, PostgreSQL, MQTT, Bun native WebSocket và FCM).

## Contract tích hợp chính với `backend-iot`
- **Auth Native (Bearer opaque session)**: `POST /api/auth/native/login`, `GET /api/auth/me`, `POST /api/auth/native/logout` (không gửi `Origin` hoặc `Cookie`; mọi mutation yêu cầu `Content-Type: application/json`).
- **Nodes & Readings**: `GET /api/nodes`, `GET /api/nodes/:id/latest`, `GET /api/nodes/:id/readings` (UTC ISO 8601 + keyset `next_cursor`).
- **Alerts**: `GET /api/alerts`, `PATCH /api/alerts/:id/ack`.
- **Commands (Mock Ping E2E)**: `POST /api/nodes/:id/commands`, `GET /api/nodes/:id/commands/:commandId`.
- **Realtime**: `GET /ws/native` (`Authorization: Bearer <token>`, best-effort + REST resync khi reconnect).
- **FCM Push**: `POST /api/push/devices`, `DELETE /api/push/devices/:device_id`.

## Công cụ phát triển & kiểm thử local (`tools/local-dev/`)
Yêu cầu thư mục `backend-iot/` nằm ngang hàng với `android-iot/` và đã cấu hình `.env` + `docker/mosquitto/password_file`.

```powershell
# 1. Khởi chạy backend stack local (mở port 3000 & MQTT ra 127.0.0.1 trên Docker Desktop)
cd ..\backend-iot
docker compose -f compose.yaml -f ..\android-iot\tools\local-dev\compose.local.yaml up -d

# 2. Cài dependency cho mock node & chạy smoke test E2E
cd ..\android-iot\tools\local-dev
bun install
bun run smoke-e2e

# 3. Chạy mock ESP32 node giả lập liên tục (chu kỳ 10s + phản hồi ping/pong)
bun run mock-node -- --node kho_A_01
```

> Không commit `.env`, `password_file`, `google-services.json` hoặc keystore lên Git.

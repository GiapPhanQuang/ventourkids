# GPS Emulator (Flutter) — VentourKid

App riêng trong `05-Development/gpsemulator`. **Không** nằm trong `ventourkid-mobile`.
Mobile chỉ xem tracking qua REST/SSE; emulator này publish MQTT telemetry từ GPS điện thoại thật.

## Cần gì để chạy được

Từ lúc **issue / reveal** device trên backend (`DeviceRegistry`), lấy:

| Field | Ví dụ | Dùng để |
|-------|--------|---------|
| `deviceCode` | `VTK-GPS-03` | Payload telemetry |
| `credentialRef` | `CR-abcd1234` | Bắt buộc protocol v2 |
| `secret` | chuỗi Base64-looking | HMAC UTF-8 as-is (**không** decode) |
| `mqttClientId` | `client_vtk-gps-03` | Paste exact value from provisioning |
| `mqttUsername` | `device_vtk-gps-03` | Paste exact value from provisioning |
| `mqttPassword` | … | Dynsec broker auth |
| `mqttTopic` | `ventourkids/v1/devices/device_vtk-gps-03/telemetry` | Paste exact publish topic |

## Chạy

```bash
cd 05-Development/gpsemulator
cp .env.example .env   # optional overrides
flutter pub get
flutter run
```

Điền Host/Port MQTT (ngrok/local), paste credential → **Kết nối** → **Gửi toạ độ**.

## Fixes đã áp dụng (ingest)

- Gửi `credentialRef` trong JSON + canonical v2
- `recordedAt`: ký bằng epoch millis **và** JSON ISO đủ ms (cùng Instant)
- Use the exact MQTT client ID, username and topic issued by provisioning
- MQTT `authenticateAs(username, password)` + client ID from provisioning
- Label secret: paste as-is (UTF-8), không “decode Base64”
- Không publish POSITION khi GPS null
- Guard gửi chồng (`_sending`), `mounted` trên setState, dispose controllers

## Không phải bug

App đọc GPS máy thật — không fake lộ trình. Muốn mô phỏng path: dùng mock location của Android / Xcode.

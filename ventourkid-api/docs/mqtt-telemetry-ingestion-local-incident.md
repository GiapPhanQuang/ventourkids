# Sự cố MQTT telemetry không vào API/DB: tái hiện local và cách khắc phục

- Ngày kiểm tra: 13/08/2026 (UTC+7)
- Broker: Eclipse Mosquitto 2.0.22 + Dynamic Security
- Môi trường tái hiện: Docker local (`docker-compose.yml`)
- Phạm vi: GPS device → MQTT TLS → `ventourkid-api` → `telemetry_events`

## 1. Triệu chứng ở VPS

GPS Emulator hiển thị kết nối thành công và publish QoS 1 thành công, nhưng trang vận hành vẫn báo mất kết nối, không có telemetry mới trong bảng `telemetry_events`, và API không in log ingest.

Các dấu hiệu dễ gây nhầm lẫn:

```text
Client client_vtk-gps-03 received CONNACK (0)
PUBLISH CONFIRMED ... (PUBACK)
```

`CONNACK (0)` chỉ nói MQTT username/password/client ID được broker chấp nhận. `PUBACK` chỉ nói broker đã xử lý PUBLISH; với MQTT v5 cần xem reason code trong broker log để biết có bị từ chối quyền publish hay không.

Các dòng `auto-... connected/disconnected` mỗi 10 giây trong log Mosquitto là healthcheck `mosquitto_sub` của Docker Compose. Đây không phải GPS device reconnect.

## 2. Cấu hình local dùng để tái hiện

API luôn kết nối nội bộ qua TLS:

```dotenv
TRACKING_MQTT_BROKER_URL=ssl://mqtt:8883
TRACKING_MQTT_REQUIRE_TLS=true
TRACKING_MQTT_TRUST_STORE=/run/mqtt-certs/truststore.p12
TRACKING_MQTT_TRUST_STORE_TYPE=PKCS12
TRACKING_MQTT_TOPIC=ventourkids/v1/devices/+/telemetry
```

Khi chạy bằng Docker Compose, không ghi `$share/...` trực tiếp trong `.env`: Compose sẽ coi `$share` là biến môi trường. Dùng `$$share/...` nếu thực sự cần shared subscription. Trong lần tái hiện này đã dùng wildcard thường để loại shared subscription khỏi biến số chẩn đoán.

## 3. Bằng chứng tái hiện local

### 3.1 API đã subscribe đúng

Sau khi bật `log_type debug` tạm thời trên Mosquitto, broker ghi nhận:

```text
New client connected ... as ventourkids-api-tracking-ingestion ... u'ventourkids-api'
Received SUBSCRIBE from ventourkids-api-tracking-ingestion
    ventourkids/v1/devices/+/telemetry (QoS 1)
Sending SUBACK to ventourkids-api-tracking-ingestion
```

TLS, truststore, kết nối API và MQTT subscription đều hoạt động.

### 3.2 Lỗi quyền publish bị che bởi log client đơn giản

Role cũ cấp ACL bằng placeholder `%u`:

```text
publishClientSend : allow : ventourkids/v1/devices/%u/telemetry
```

Với broker 2.0.22 đã chạy ở local, thiết bị test có username `device_local-gps-03` vẫn bị từ chối khi publish topic tương ứng:

```text
Denied PUBLISH from client_local-gps-03 ...
  'ventourkids/v1/devices/device_local-gps-03/telemetry'
Sending PUBACK to client_local-gps-03 (m1, rc135)
```

`rc135` là **Not authorized**. Vì client emulator trước đó chỉ in `PUBACK`, người vận hành có thể tưởng publish thành công dù broker từ chối nội dung.

### 3.3 Cấp quyền theo topic chính xác và xác nhận forwarding

Khi device được gắn role chỉ cho đúng topic của nó:

```text
publishClientSend : allow : ventourkids/v1/devices/device_local-gps-03/telemetry
```

broker nhận và chuyển packet cho API:

```text
Received PUBLISH from client_local-gps-03 ...
Sending PUBLISH to ventourkids-api-tracking-ingestion ...
Received PUBACK from ventourkids-api-tracking-ingestion (Mid: 1, RC:0)
```

API xác nhận listener đã nhận payload:

```text
Received MQTT telemetry:
  topic=ventourkids/v1/devices/device_local-gps-03/telemetry,
  payloadBytes=54
```

Payload test cố tình đơn giản nên bị parse fail (`Unexpected character ... expecting double-quote`). Đây là bằng chứng đường truyền đã thông, đồng thời xác nhận `telemetry_events` chỉ được ghi sau khi JSON hợp lệ, credential active, nonce và HMAC hợp lệ.

## 4. Nguyên nhân gốc

Không phải TLS, CA, hostname/SAN, Java truststore hay API không subscribe.

Nguyên nhân là ACL publish telemetry sử dụng `%u` trong role dùng chung. Trong điều kiện Mosquitto 2.0.22 đã tái hiện, ACL đó không cho phép username thực tế publish topic đã thay `%u`, nên broker từ chối PUBLISH với `rc135`.

Tác động: GPS có thể CONNECT được và UI có thể hiển thị “đã kết nối”, nhưng packet telemetry không tới API, nên không có event DB và trạng thái thiết bị không online.

## 5. Bản sửa source

File đã sửa:

`src/main/java/com/ventourkids/features/tracking/service/MosquittoDynamicSecurityClient.java`

Thay vì một role chung `ventourkids-gps-telemetry` chứa `%u`, API tạo role riêng theo broker username:

```text
ventourkids-gps-telemetry-device_vtk-gps-03
```

Role đó chỉ có hai quyền publish tối thiểu:

```text
ventourkids/v1/devices/device_vtk-gps-03/telemetry
ventourkids/tracking/devices/device_vtk-gps-03/telemetry
```

Sau đó role được gắn riêng cho đúng MQTT client `device_vtk-gps-03`. Đây là least privilege: một device không thể publish sang topic của device khác.

`mvnw -DskipTests compile` đã chạy thành công sau thay đổi.

## 6. Triển khai VPS

1. Commit/push bản sửa API và deploy image mới.
2. Đợi API health `healthy`.
3. Với từng GPS device đang active, chọn **Thử lại broker**. Nếu thao tác này không cấp lại role do trạng thái broker sync không chạy, xoay credential rồi lấy bundle mới.
4. Emulator/firmware phải dùng bundle mới sau khi xoay credential.
5. Kiểm tra role trên broker:

```bash
cd ~/ventourkid
docker compose -f docker-compose.prod.yml exec mqtt \
  mosquitto_ctrl -h localhost -p 8883 \
  --cafile /mosquitto/certs/ca.crt \
  -u "$MQTT_DYNSEC_ADMIN_USERNAME" \
  -P "$MQTT_DYNSEC_ADMIN_PASSWORD" \
  dynsec getClient device_vtk-gps-03
```

Kết quả phải có role dạng:

```text
ventourkids-gps-telemetry-device_vtk-gps-03
```

6. Bật emulator, gửi một packet, rồi xem log:

```bash
docker compose -f docker-compose.prod.yml logs -f mqtt \
  | grep -Ei 'device_vtk-gps-03|tracking-ingestion|Denied PUBLISH|PUBACK'

docker compose -f docker-compose.prod.yml logs -f ventourkid-api \
  | grep -Ei 'Received MQTT telemetry|MQTT telemetry ingested|Failed to parse|Invalid signature|nonce'
```

Kỳ vọng khi thành công:

```text
Received PUBLISH from client_vtk-gps-03
Sending PUBLISH to ventourkids-api-tracking-ingestion
Received MQTT telemetry: ...
MQTT telemetry ingested: ...
```

## 7. Phân biệt các trạng thái

| Quan sát | Ý nghĩa | Việc cần làm |
|---|---|---|
| `CONNACK (0)` | Kết nối/auth MQTT thành công | Chưa chứng minh publish được |
| `PUBACK rc0` và broker `Received PUBLISH` | Broker chấp nhận packet | Kiểm tra forwarding/API validation |
| `PUBACK rc135` hoặc `Denied PUBLISH` | ACL publish từ chối | Re-provision role exact-topic |
| `Sending PUBLISH to ventourkids-api-tracking-ingestion` | Broker đã forward tới API | Kiểm tra JSON/HMAC/nonce/credential |
| `Received MQTT telemetry` | Listener API đã nhận packet | Kiểm tra validation/ingest nếu DB chưa có event |
| `MQTT telemetry ingested` | Event đã qua validation và được lưu | UI có thể cần refresh/realtime riêng |

## 8. Lưu ý payload hợp lệ

Một telemetry production tối thiểu không thể chỉ gồm `lat/lng`. API yêu cầu JSON theo `TelemetryIngestRequest`, bao gồm ít nhất nonce, signature và các trường position hợp lệ. Với protocol v2 còn cần `credentialRef`; chữ ký HMAC phải được tạo theo canonical payload và secret của credential active.

Do đó, khi broker đã forward nhưng log có `Invalid signature`, `nonce is required`, `credentialRef is required` hoặc `Failed to parse`, không sửa TLS/ACL nữa. Kiểm tra bundle mà emulator/firmware đang dùng và thuật toán canonical/HMAC.

## 9. Dọn debug local

`log_type debug`, `log_type subscribe` và `log_type unsubscribe` chỉ được bật tạm thời để chẩn đoán. Chúng đã được gỡ khỏi `mosquitto/config/mosquitto.conf`; không để debug log ở production vì có thể làm log rất lớn.

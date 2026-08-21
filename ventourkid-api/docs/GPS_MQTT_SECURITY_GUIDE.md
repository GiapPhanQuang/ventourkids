# Hướng dẫn cấu hình và bảo mật luồng GPS/MQTT

> **DEPRECATED (2026-08):** Luồng thiết bị GPS phần cứng + MQTT đã được gỡ.
> Vị trí realtime hiện lấy từ GPS điện thoại HDV được gán trên xe
> (`operation_vehicles.tour_guide_profile_id` → `POST /api/v1/tracking/telemetry`).
> Tài liệu dưới đây chỉ còn giá trị lịch sử.

# Hướng dẫn cấu hình và bảo mật luồng GPS/MQTT (lịch sử)

Tài liệu này mô tả luồng GPS hiện có của VentourKids khi triển khai bằng Docker Compose production. Phạm vi là thiết bị GPS hoặc ứng dụng GPS emulator gửi telemetry đến broker Mosquitto, sau đó backend nhận và xử lý dữ liệu. Tài liệu không thay thế việc kiểm thử trên VPS và thiết bị thật.

## 1. Tóm tắt để trình bày

> Thiết bị GPS gửi vị trí bằng MQTT qua TLS trên cổng 8883. MQTT phù hợp vì kết nối nhẹ, duy trì lâu và publish được các gói telemetry nhỏ theo thời gian thực. Mỗi thiết bị được cấp định danh MQTT riêng và chỉ được publish vào topic của chính nó. Bản tin còn được ký HMAC-SHA256 bằng secret riêng của thiết bị; backend xác thực chữ ký, đối chiếu định danh từ topic, kiểm tra nonce duy nhất và thời gian gửi trước khi lưu dữ liệu. Vì vậy, TLS bảo vệ đường truyền, ACL broker giới hạn quyền publish, còn HMAC + nonce + timestamp bảo vệ tính toàn vẹn, nguồn gốc và chống phát lại bản tin.

```text
GPS device / GPS emulator
  |  MQTT over TLS (port 8883), QoS 1
  |  username + password + topic ACL
  |  JSON telemetry signed with HMAC-SHA256
  v
Mosquitto Dynamic Security
  |  shared subscription
  v
VentourKids API
  |  resolve device from MQTT topic
  |  verify HMAC, timestamp and unique nonce
  v
PostgreSQL telemetry_events -> realtime map / geofence / audit
```

## 2. Thành phần và trách nhiệm

| Thành phần | Trách nhiệm |
| --- | --- |
| GPS device hoặc GPS emulator | Lấy tọa độ, tạo `nonce`, tạo payload canonical, ký HMAC, publish MQTT. |
| Mosquitto | Nhận kết nối TLS, xác thực MQTT user/password, thực thi ACL topic bằng Dynamic Security. |
| Backend API | Subscribe MQTT, ánh xạ topic sang thiết bị đã cấp, kiểm tra HMAC/nonce/timestamp, lưu telemetry và cập nhật map. |
| PostgreSQL | Lưu credential đã mã hóa, telemetry, hash nonce/chữ ký và ràng buộc nonce duy nhất theo thiết bị. |
| Kafka/Realtime processing | Phát sự kiện nội bộ và đồng bộ dữ liệu đã được backend chấp nhận; không thay thế bước xác thực telemetry. |

## 3. Cấu hình production cần có

Trong `.env` trên VPS, đặt các giá trị sau. Không commit file `.env` hoặc secret vào Git.

```env
TRACKING_MQTT_ENABLED=true
TRACKING_MQTT_TLS_PORT=8883
TRACKING_MQTT_TOPIC='$share/ventourkids-ingestors/ventourkids/v1/devices/+/telemetry'
TRACKING_MQTT_CLIENT_ID=ventourkids-api-tracking-ingestion
TRACKING_MQTT_QOS=1
TRACKING_MQTT_REQUIRE_TLS=true

MQTT_DYNSEC_ADMIN_USERNAME=ventourkids-api
MQTT_DYNSEC_ADMIN_PASSWORD=<strong-unique-secret>
MQTT_TLS_TRUSTSTORE_PASSWORD=<strong-unique-secret>
TRACKING_MQTT_TRUST_STORE_PASSWORD=
TRACKING_BROKER_PROVISIONING_ENABLED=true
```

`TRACKING_MQTT_TRUST_STORE_PASSWORD` có thể để trống vì Compose dùng `MQTT_TLS_TRUSTSTORE_PASSWORD` làm fallback. Chỉ đặt riêng khi cần xoay password truststore độc lập.

### Ý nghĩa topic shared subscription

Topic MQTT thực của thiết bị là:

```text
ventourkids/v1/devices/<mqtt-username>/telemetry
```

Backend subscribe:

```text
$share/ventourkids-ingestors/ventourkids/v1/devices/+/telemetry
```

`$share/<group>/...` là shared subscription chuẩn MQTT: nếu có nhiều backend consumer cùng group, một bản tin chỉ được một consumer nhận. Dấu `$$` chỉ dùng trong giá trị mặc định YAML Compose để escape ký tự `$`; trong `.env` dùng literal `'$share/...'` như ví dụ trên.

### QoS MQTT: mức đảm bảo giao bản tin

`TRACKING_MQTT_QOS=1` là QoS cho subscription/processing telemetry hiện tại. QoS không phải là mã hóa; nó quy định cách client và broker xác nhận việc giao một MQTT message.

| QoS | Tên | Ý nghĩa | Phù hợp với GPS? |
| --- | --- | --- | --- |
| `0` | At most once | Gửi không cần ACK; mất sóng là có thể mất bản tin. | Chỉ phù hợp khi chấp nhận mất điểm telemetry. |
| `1` | At least once | Bên gửi retry đến khi nhận ACK; có thể nhận cùng bản tin nhiều hơn một lần. | **Đang dùng**: ưu tiên không mất dữ liệu, backend xử lý duplicate bằng nonce. |
| `2` | Exactly once | Bắt tay nhiều bước để giao đúng một lần ở MQTT layer. | Thường quá nặng cho tracker LTE; vẫn không thay thế xác thực HMAC. |

QoS 1 không có nghĩa dữ liệu end-to-end “chắc chắn chỉ một lần”. Khi ACK bị mất, client có thể publish lại và broker/backend nhận duplicate. Vì vậy mỗi telemetry vẫn phải có `nonce` mới; unique nonce theo thiết bị là lớp idempotency dữ liệu ở backend. QoS 1 + nonce giúp cân bằng độ tin cậy và chi phí mạng/điện cho GPS tracker.

## 4. TLS: mã hóa đường truyền

Mosquitto lắng nghe MQTT trên port `8883`, tắt anonymous access và yêu cầu TLS 1.2:

```conf
listener 8883 0.0.0.0
allow_anonymous false
cafile /mosquitto/certs/ca.crt
certfile /mosquitto/certs/server.crt
keyfile /mosquitto/certs/server.key
tls_version tlsv1.2
```

Khi khởi tạo lần đầu, container `mqtt-init` tạo CA nội bộ, server certificate và PKCS12 truststore. Backend dùng truststore ở `/run/mqtt-certs/truststore.p12` để tin cậy broker nội bộ.

### TLS đang được cấu hình như thế nào

1. `mqtt-init` tạo hoặc giữ lại CA và private key trong named volume `ventourkid_mqtt_certs`.
2. `mqtt-init` dùng `keytool -importcert` tạo `truststore.p12` chứa CA dưới dạng `trustedCertEntry`; đây là định dạng Java backend đọc được.
3. Broker Mosquitto nạp `ca.crt`, `server.crt`, `server.key`, chỉ mở listener TLS `8883`, yêu cầu ít nhất TLS 1.2 và tắt anonymous access.
4. API backend nạp `/run/mqtt-certs/truststore.p12`, dùng `TRACKING_MQTT_TRUST_STORE_PASSWORD` và tạo `SSLSocketFactory` trước khi connect broker `ssl://mqtt:8883`.
5. GPS device/emulator phải cài CA tương ứng, kết nối bằng hostname khớp certificate và kiểm tra certificate chain trước khi gửi MQTT credentials hoặc telemetry.

TLS 1.2 không cố định một thuật toán mã hóa duy nhất trong file Compose. Client và broker sẽ thương lượng cipher suite chung khi handshake, thường gồm trao đổi khóa có forward secrecy (ví dụ ECDHE), server certificate để xác thực broker, rồi mã hóa dữ liệu phiên bằng symmetric authenticated encryption như AES-GCM hoặc ChaCha20-Poly1305 nếu hai phía hỗ trợ. Không nên ghi cứng tên cipher khi chưa kiểm tra handshake thực tế trên VPS.

### Ví dụ: telemetry qua MQTT over TLS được bảo vệ thế nào

Giả sử device chuẩn bị JSON sau:

```json
{
  "deviceCode": "VTK-GPS-01",
  "credentialRef": "cred-2026-001",
  "eventType": "POSITION",
  "latitude": 10.7769,
  "longitude": 106.7009,
  "recordedAt": "2026-08-13T09:00:00Z",
  "nonce": "a-new-random-value",
  "signature": "<HMAC-SHA256-base64url>"
}
```

Trình tự bảo vệ là:

```text
1. Device canonicalize JSON fields và ký HMAC-SHA256 bằng device secret.
2. Device tạo MQTT PUBLISH: topic + JSON payload.
3. TLS encrypt MQTT PUBLISH thành TLS records bằng session key đã thương lượng.
4. Trên Internet/VPS network chỉ thấy TLS ciphertext, không đọc được topic,
   username/password MQTT hay latitude/longitude nếu TLS được verify đúng.
5. Mosquitto giải mã TLS trong process broker, kiểm tra MQTT credentials + ACL.
6. Broker gửi bản tin cho API qua kết nối MQTT/TLS riêng của API; API giải mã rồi tự verify HMAC + nonce + timestamp.
```

TLS mã hóa **đường truyền** từ device đến broker. HMAC không mã hóa GPS; nó đảm bảo JSON không bị sửa và chỉ người có secret mới tạo được signature hợp lệ. Sau khi broker TLS-terminate, payload ở dạng plaintext trong process broker/backend; vì vậy quyền truy cập VPS, Docker network và log cũng phải được bảo vệ.

### Ví dụ: telemetry qua HTTPS fallback được bảo vệ thế nào

Hệ thống có endpoint dự phòng `/api/v1/tracking/device-telemetry`. Khi dùng HTTPS, payload JSON và HMAC không đổi về mục đích bảo mật, chỉ thay MQTT PUBLISH bằng HTTP request:

```text
POST /api/v1/tracking/device-telemetry HTTP/1.1
Host: api.ventourkids.io.vn
Content-Type: application/json

{ telemetry JSON có nonce và signature }
```

Trước khi rời device, toàn bộ HTTP request line, headers và JSON body được TLS mã hóa. Trên mạng chỉ thấy TLS ciphertext. Nginx Proxy Manager/API decrypt TLS ở điểm terminate HTTPS; backend tiếp tục kiểm tra HMAC, nonce và timestamp như luồng MQTT. HTTPS không tự tạo MQTT ACL, nên HTTPS fallback phải dựa vào device credential/HMAC và các kiểm soát rate limit/validation của API.

```text
MQTT/TLS:  device -- encrypted TLS --> Mosquitto -- encrypted MQTT/TLS --> API
HTTPS:     device -- encrypted TLS --> NPM/API -- internal Docker --> API
                         ^
                    TLS termination point
```

Điểm chung: TLS bảo mật dữ liệu **trên đường truyền**; HMAC + nonce/timestamp bảo vệ tính hợp lệ của telemetry sau khi TLS đã kết thúc. Hai lớp bổ sung cho nhau, không thay thế nhau.

### Hiện trạng và giới hạn TLS

Đây là **TLS một chiều**, không phải mutual TLS (mTLS): cấu hình hiện tại là `require_certificate false`. Broker chứng minh danh tính với client; client dùng username/password, chưa xuất trình client certificate.

Certificate tự sinh hiện chỉ có SAN `mqtt`, `localhost`, và `127.0.0.1`. Vì vậy không được khẳng định thiết bị Internet đang xác minh hostname public một cách đầy đủ nếu chúng kết nối qua IP VPS hoặc `mqtt.ventourkids.io.vn`.

Để harden production cho thiết bị ngoài Internet:

1. Tạo DNS `mqtt.<domain>` trỏ VPS.
2. Cấp certificate có SAN đúng `mqtt.<domain>` từ CA đáng tin cậy, hoặc phát hành CA riêng và cài CA đó vào từng thiết bị.
3. Cấu hình thiết bị bắt buộc verify certificate chain và hostname; không dùng chế độ "accept any certificate" hoặc `--insecure`.
4. Khi đội thiết bị/hạ tầng sẵn sàng, cân nhắc `require_certificate true` và cấp client certificate riêng cho từng thiết bị. Khi đó vẫn giữ MQTT credentials và HMAC như defense in depth.

## 5. MQTT authentication và ACL

Mosquitto Dynamic Security lưu policy broker trong named Docker volume `ventourkid_mqtt_dynsec`, tại file trong container:

```text
/mosquitto/dynamic-security/dynamic-security.json
```

Backend provisioning tạo MQTT client cho từng thiết bị, gắn role `ventourkids-gps-telemetry`, và role chỉ cho phép publish:

```text
ventourkids/v1/devices/%u/telemetry
ventourkids/tracking/devices/%u/telemetry
```

`%u` là username của MQTT client đang đăng nhập. Nhờ vậy thiết bị A không thể publish vào topic của thiết bị B, kể cả khi nó tự thay `deviceCode` trong JSON.

Backend cũng không tin `deviceCode` do client tự khai. Khi nhận MQTT message, backend lấy username từ topic, tìm credential đang active theo username, rồi tự suy ra `deviceCode`; nếu JSON khai một mã thiết bị khác, bản tin bị bỏ.

Khi thiết bị bị revoke, backend đánh dấu credential revoked và gửi lệnh `disableClient` đến Dynamic Security broker. Cần kiểm tra trạng thái broker sync sau khi revoke; nếu broker unavailable, credential có thể chờ retry đồng bộ.

## 6. HMAC-SHA256: xác thực và toàn vẹn payload

TLS bảo vệ kết nối, nhưng HMAC bảo vệ chính nội dung telemetry. Mỗi credential thiết bị có một secret riêng. Secret được cấp lúc provisioning, lưu mã hóa ở backend và không được ghi log.

Với protocol v2, client tạo chuỗi canonical gồm các trường sau, theo đúng thứ tự và ký tự phân cách `|`:

```text
v2 |
deviceCode | credentialRef | bootId | eventId | nonce | eventType |
latitude | longitude | accuracyMeters | sourceType | headingDegrees |
altitudeMeters | batteryLevel | signalQuality | firmwareVersion |
buffered | recordedAtEpochMillis
```

Các chuỗi nhạy cảm với ký tự phân cách được Base64URL trước khi ghép; số thập phân được chuẩn hóa không có số 0 dư. Client tính:

```text
signature = Base64URL-no-padding(HMAC-SHA256(deviceSecret, canonicalPayload))
```

Backend tìm credential active qua `credentialRef` của protocol v2, giải mã secret ở server, tự dựng lại canonical payload, tính HMAC và so sánh constant-time. Nếu signature thiếu, sai định dạng hoặc không trùng, request bị từ chối với `401 INVALID_DEVICE_CREDENTIAL`.

### Ví dụ HMAC v2 được tạo như thế nào

HMAC không ký chuỗi JSON nguyên gốc, vì JSON có thể thay đổi thứ tự key hoặc format số mà vẫn cùng ý nghĩa. Client và server cùng tạo một **canonical payload** theo thứ tự cố định, nối các field bằng ký tự `|`, sau đó ký bytes UTF-8 của chuỗi đó.

**Canonical** nghĩa là “dạng chuẩn duy nhất”. Một dữ liệu chỉ có một cách biểu diễn trước khi ký. Ví dụ hai JSON sau mang cùng tọa độ, nhưng raw text khác nhau nên nếu ký trực tiếp JSON sẽ cho hai chữ ký khác nhau:

```json
{"latitude":10.5000,"longitude":106.7009,"eventType":"position"}
```

```json
{"eventType":"POSITION","longitude":106.7009,"latitude":10.5}
```

Canonicalization biến cả hai về một quy tắc cố định, ví dụ `POSITION|10.5|106.7009`. Nhờ đó firmware và backend luôn tính cùng một HMAC cho cùng dữ liệu nghiệp vụ, không phụ thuộc thứ tự JSON, khoảng trắng, chữ hoa/thường hay số `0` dư. Nếu bất kỳ field đã ký nào bị thay đổi, canonical payload thay đổi và chữ ký cũ không còn hợp lệ.

Quy tắc protocol v2:

1. Dùng đúng thứ tự field dưới đây; field thiếu được biểu diễn bằng chuỗi rỗng.
2. `deviceCode`, `credentialRef`, `nonce`, `firmwareVersion` được `trim`, rồi Base64URL **không padding** trước khi ghép để không làm hỏng dấu `|`.
3. `eventType` và `sourceType` chuyển sang uppercase; `eventType` thiếu mặc định là `POSITION`.
4. Số thập phân dùng biểu diễn plain decimal, bỏ số 0 cuối không cần thiết: `10.5000` thành `10.5`.
5. `buffered=true` là `1`, các giá trị khác là `0`; `recordedAt` là epoch milliseconds UTC.

```text
canonicalPayloadV2 =
  "v2" |
  base64url(trim(deviceCode)) |
  base64url(trim(credentialRef)) |
  bootId |
  eventId |
  base64url(trim(nonce)) |
  uppercase(eventType or "POSITION") |
  plainDecimal(latitude) |
  plainDecimal(longitude) |
  plainDecimal(accuracyMeters) |
  uppercase(sourceType) |
  plainDecimal(headingDegrees) |
  plainDecimal(altitudeMeters) |
  batteryLevel |
  signalQuality |
  base64url(trim(firmwareVersion)) |
  ("1" if buffered else "0") |
  recordedAt.toEpochMilli()
```

Ví dụ minh họa (giá trị Base64URL được rút gọn để dễ đọc):

```text
v2|VlRLLUdQUy0wMQ|Y3JlZC0yMDI2LTAwMQ|<boot-id>|<event-id>|<nonce-b64url>|POSITION|10.7769|106.7009|8.5|GPS|90|4.2|80|3|MS4yLjA|0|1786602000000
```

Client dùng secret riêng của device làm HMAC key, không dùng MQTT password hoặc JWT:

```text
macBytes  = HMAC-SHA256(key = deviceSecretUtf8, message = canonicalPayloadUtf8)
signature = Base64URL-without-padding(macBytes)
```

Pseudocode firmware/emulator:

```text
nonce = base64url(secureRandom(16 bytes))
payload = canonicalizeV2(telemetry, nonce)
signature = base64urlNoPadding(hmacSha256(utf8(deviceSecret), utf8(payload)))

telemetry.nonce = nonce
telemetry.signature = signature
publishMqtt(topic, jsonEncode(telemetry), qos = 1)
```

Không log `deviceSecret`, canonical payload đầy đủ hoặc signature ở production. Khi nhận, server thực hiện chính các bước canonicalize + HMAC như trên và dùng so sánh constant-time (`MessageDigest.isEqual`) để tránh lộ thông tin từ thời gian so sánh.

### Quy tắc bắt buộc cho firmware/emulator

- Không tự đổi thứ tự field, format timestamp hoặc format số khi ký.
- Không ký JSON raw; ký canonical payload theo contract v2.
- Dùng secret UTF-8 nguyên văn được cấp; không Base64-decode secret nếu provisioning không nói rõ nó là Base64.
- Không đưa secret, MQTT password hoặc truststore password vào log, telemetry payload, Git hay ảnh chụp màn hình.
- Khi xoay credential, cập nhật đồng thời `credentialRef`, secret, username/password MQTT và topic được cấp.

## 7. Nonce, timestamp và chống replay attack

### Nonce

`nonce` là chuỗi ngẫu nhiên mới cho mỗi bản tin. Nó nằm trong dữ liệu được HMAC ký, nên người tấn công không thể thay nonce mà vẫn giữ signature hợp lệ.

Backend không lưu nonce raw. Backend tính `SHA-256(nonce)` rồi lưu `nonce_hash`; database có unique index theo cặp `(device_id, nonce_hash)`. Vì vậy cùng một thiết bị gửi lại đúng bản tin với cùng nonce sẽ va chạm unique constraint và không tạo thêm telemetry event. Có thể dùng cùng nonce ở hai thiết bị khác nhau mà không xung đột, vì secret và device identity khác nhau.

Nonce không nên dựa chỉ vào timestamp hoặc sequence number. Khuyến nghị firmware tạo ít nhất 128 bit ngẫu nhiên bằng CSPRNG; gửi Base64URL/hex. Ví dụ khái niệm:

```text
nonce = base64url(secureRandom(16 bytes))
```

### Timestamp và offline buffer

Payload có `recordedAt` là thời điểm thiết bị ghi nhận vị trí. Server hiện từ chối timestamp:

- lớn hơn thời gian server quá 10 phút;
- cũ hơn thời gian server quá 2 ngày.

Khoảng quá khứ rộng hơn 10 phút là chủ đích để chấp nhận telemetry đã buffer khi mất sóng. Vì vậy timestamp không thay thế nonce: nonce unique mới là lớp chặn replay; timestamp chỉ giới hạn thời gian hợp lệ và phát hiện clock lệch bất thường.

`bootId` và sequence number hỗ trợ quan sát chất lượng truyền, phát hiện reboot/gap và sắp xếp vận hành. Không được coi chúng là cơ chế thay thế cho nonce.

## 8. Luồng nhận bản tin

1. Thiết bị kết nối TLS tới broker, xác thực MQTT username/password.
2. Broker đối chiếu ACL; chỉ cho publish đúng topic theo `%u`.
3. Backend nhận từ shared subscription và lấy MQTT username từ topic.
4. Backend tìm credential `ACTIVE` theo username, tự gán `deviceCode` từ credential.
5. Backend yêu cầu `nonce`, `signature`, và với protocol v2 yêu cầu `credentialRef`.
6. Backend xác thực HMAC-SHA256 trước khi dùng dữ liệu GPS.
7. Backend kiểm tra thiết bị chưa revoked/retired, kiểm tra tọa độ/event type và timestamp.
8. Backend lưu hash nonce/signature, telemetry event và cập nhật trạng thái signal/map nếu quality được chấp nhận.

Nếu message không qua bất kỳ bước nào, nó không được dùng để cập nhật vị trí vận hành.

## 9. Kiểm tra triển khai trên VPS

> Chạy các lệnh bằng user có quyền Docker. Không in `.env` hay secret ra màn hình/log CI.

Kiểm tra container và health:

```bash
cd ~/ventourkid
docker compose -f docker-compose.prod.yml ps
docker logs --tail 100 ventourkid-mqtt
docker logs --tail 200 ventourkid-ventourkid-api-1
```

Xác nhận broker đang dùng TLS và Dynamic Security:

```bash
docker exec ventourkid-mqtt sh -c 'grep -E "allow_anonymous|tls_version|dynamic-security" /mosquitto/config/mosquitto.conf'
docker volume inspect ventourkid_mqtt_dynsec
```

Kiểm tra ACL/client phải thực hiện thông qua Dynamic Security admin hoặc API provisioning, không sửa tay JSON khi broker đang chạy. Nếu buộc phải kiểm tra file, chỉ đọc từ container và tránh để lộ password hash hoặc metadata credential trên terminal chia sẻ.

## 10. Vận hành an toàn

- Firewall VPS: chỉ mở `80`, `443` và `8883` khi GPS Internet cần MQTT; SSH chỉ allowlist IP/quản lý bằng VPN. Không public Redis, Kafka, Elasticsearch, Prometheus hoặc NPM Admin port `81`.
- `MQTT_DYNSEC_ADMIN_PASSWORD`, MQTT password từng thiết bị, và HMAC secret phải khác nhau và đủ mạnh. Không dùng cùng một secret cho nhiều thiết bị.
- Sao lưu named volume `ventourkid_mqtt_dynsec` cùng kế hoạch khôi phục. Mất volume này làm mất ACL/client broker ngay cả khi DB vẫn còn credential.
- Theo dõi log lỗi xác thực, telemetry reject và retry provisioning. Đột biến signature/ACL failures có thể là sai cấu hình firmware hoặc dấu hiệu credential bị lộ.
- Khi nghi lộ credential: revoke device, disable MQTT client, cấp credential/secret/topic mới, cập nhật thiết bị, sau đó xác minh telemetry cũ không còn được chấp nhận.
- Kiểm thử replay: gửi lại cùng payload và nonce; hệ thống phải không tạo telemetry event thứ hai. Kiểm thử giả mạo: đổi latitude hoặc timestamp nhưng giữ signature cũ; backend phải từ chối HMAC.

## 11. Checklist trước production

- [ ] `TRACKING_MQTT_REQUIRE_TLS=true` và thiết bị verify certificate/hostname.
- [ ] Anonymous MQTT tắt; mỗi thiết bị có username/password/secret riêng.
- [ ] Dynamic Security provisioning, ACL và revoke đã được test trên broker thật.
- [ ] Cert SAN khớp hostname public nếu thiết bị kết nối qua Internet.
- [ ] Port `8883` có firewall policy phù hợp; port nội bộ không public.
- [ ] Telemetry HMAC v2, nonce ngẫu nhiên và timestamp đã được test bằng thiết bị/emulator.
- [ ] Kiểm thử duplicate nonce, signature sai, credential revoked, topic sai và thiết bị offline-buffer.
- [ ] Backup/restore cho DB và volume `ventourkid_mqtt_dynsec` đã được thực hành ở môi trường non-production.

## 12. Giới hạn cần trình bày trung thực

- Code/config chứng minh các lớp TLS, broker credential/ACL, HMAC, nonce hash và timestamp validation tồn tại. Điều đó chưa tự chứng minh certificate public, firewall, ACL thực tế, secret rotation hay thiết bị thật trên VPS đã được kiểm thử.
- TLS hiện chưa yêu cầu client certificate. Không gọi cấu hình này là mTLS.
- MQTT QoS 1 là at-least-once, nên duplicate delivery vẫn có thể xảy ra ở tầng transport; unique nonce theo thiết bị là lớp idempotency dữ liệu.
- `recordedAt` offline tối đa 2 ngày theo code hiện tại; thay đổi chính sách này phải đồng bộ với firmware buffer và acceptance criteria vận hành.

# Hướng dẫn cấu hình và bảo mật luồng GPS/MQTT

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

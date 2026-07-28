# Báo cáo sự cố MQTT / GPS Broker Provisioning

- **Ngày:** 2026-07-29 (UTC+7)
- **Môi trường:** VPS production (`docker-compose.prod.yml`)
- **Thành phần:** `ventourkid-api`, Mosquitto 2.0.22 (dynamic-security), thiết bị `VTK-GPS-01` / `VTK-GPS-02`
- **Phạm vi:** Các lỗi phát sinh khi **xoay credential GPS** và **đồng bộ broker (dynsec)**

---

## 1. Tóm tắt

Khi admin bấm xoay credential / thử lại broker, hệ thống gặp **chuỗi lỗi chồng chất** ở nhiều lớp:

| # | Triệu chứng (log/UI) | Lớp lỗi | Đã khắc phục? |
|---|----------------------|---------|---------------|
| A | `duplicate key … uq_gps_credential_mqtt_client_id` | Database / rotate credential | Fix code (clear MQTT id trên bản ghi `ROTATED`) |
| B | `Mosquitto dynamic-security command failed` (câu chung) | API ↔ Mosquitto TLS | Truststore rỗng (0 entries) — sửa bằng `keytool` |
| C | `tlsv1 alert internal error` (log Mosquitto từ IP API) | TLS handshake | Hệ quả của (B) |
| D | `addClientRole: Internal error` | Dynsec idempotency / race | Client đã có role; fix code idempotent + lock |
| E | (phụ) `not authorised` khi test từ host | Môi trường test | Expand biến host rỗng, hoặc password dynsec lệch volume |

**Kết luận cuối:** Sau khi sửa truststore, Mosquitto đã có đủ client:

- `device_vtk-gps-01` / `client_vtk-gps-01` + role `ventourkids-gps-telemetry`
- `device_vtk-gps-02` / `client_vtk-gps-02` + role `ventourkids-gps-telemetry`

Thiết bị **có thể kết nối MQTT**. UI/DB có thể vẫn `BROKER_SYNC_FAILED` cho đến khi deploy bản API idempotent hoặc cập nhật status thủ công.

---

## 2. Kiến trúc liên quan (ngắn)

```
[Admin UI] 
    → PATCH /devices/{code}/credential          (rotate)
    → POST  /devices/{code}/broker-sync/retry   (retry sync)
         ↓
[ventourkid-api]
  DeviceRegistryService.rotateCredential()
    → đánh dấu credential cũ ROTATED
    → issueCredential() insert ACTIVE mới
    → BrokerProvisioningTransactionService.synchronize()
         ↓ TLS (truststore.p12) + user dynsec admin
[Mosquitto :8883]
  plugin dynamic-security
    → createClient / setClientPassword / addClientRole
```

Cấu hình quan trọng (prod compose):

- `TRACKING_MQTT_BROKER_URL=ssl://mqtt:8883`
- `TRACKING_MQTT_USERNAME/PASSWORD` trống trong `.env` → Compose fallback sang `MQTT_DYNSEC_ADMIN_*`
- `TRACKING_MQTT_TRUST_STORE=/run/mqtt-certs/truststore.p12`
- `TRACKING_BROKER_PROVISIONING_ENABLED=true`

Admin dynsec chỉ được **init một lần** trong volume `*_mqtt_dynsec` (`mosquitto/init/init.sh`).

---

## 3. Chi tiết từng lỗi

### 3.1. Lỗi A — Trùng `mqtt_client_id` khi xoay credential

#### Triệu chứng

```text
DataIntegrityViolationException
duplicate key value violates unique constraint "uq_gps_credential_mqtt_client_id"
Detail: Key (mqtt_client_id)=(client_vtk-gps-01) already exists.
```

Call stack: `TrackingDeviceAdminController.rotateCredential` → `DeviceRegistryService.rotateCredential`.

#### Nguyên nhân

Index DB:

```sql
CREATE UNIQUE INDEX uq_gps_credential_mqtt_client_id
  ON gps_device_credentials (mqtt_client_id)
  WHERE mqtt_client_id IS NOT NULL;
```

(tương tự `uq_gps_credential_mqtt_username`)

Khi rotate:

1. Bản ghi ACTIVE cũ → `ROTATED` (đã `saveAndFlush` để tránh conflict partial unique ACTIVE).
2. Bản ghi mới luôn dùng identity ổn định: `client_<deviceCode>`, `device_<deviceCode>`.
3. Bản ghi cũ **vẫn giữ** `mqtt_client_id` / `mqtt_username` → insert mới vi phạm unique **toàn cục** (mọi status, miễn cột khác NULL).

#### Cách sửa

Trong `DeviceRegistryService.rotateCredential`, khi đánh dấu `ROTATED` phải **giải phóng** identity MQTT:

```java
existing.setStatus("ROTATED");
existing.setRotatedAt(Instant.now());
existing.setMqttClientId(null);
existing.setMqttUsername(null);
gpsDeviceCredentialRepository.saveAndFlush(existing);
```

Identity ổn định vẫn nằm trên credential ACTIVE mới; broker sync upsert cùng username với mật khẩu mới.

---

### 3.2. Lỗi B + C — Sync broker fail do truststore Java rỗng / TLS fail

#### Triệu chứng

API:

```text
GPS broker synchronization failed for device VTK-GPS-0x:
Mosquitto dynamic-security command failed
```

Mosquitto (kết nối từ API `172.18.0.x`):

```text
OpenSSL Error[0]: error:0A000438:SSL routines::tlsv1 alert internal error
Client <unknown> disconnected: Protocol error.
```

Trong khi:

- Healthcheck Mosquitto từ `127.0.0.1` (dùng `ca.crt --insecure`) → OK.
- `mosquitto_sub` với dynsec admin → OK (sau khi test đúng trong container).

#### Nguyên nhân gốc

1. `mqtt-init` tạo truststore bằng:

   ```sh
   openssl pkcs12 -export -nokeys -in ca.crt -out truststore.p12 ...
   ```

2. OpenJDK load file này ra **0 alias**:

   ```text
   keytool -list ... truststore.p12
   Your keystore contains 0 entries
   ```

3. API (Paho) dùng truststore đó → không tin CA của broker → client abort TLS (`alert internal error`).

4. Log API bọc mọi exception thành một câu `Mosquitto dynamic-security command failed` → khó nhìn ra TLS.

**Lưu ý cấu hình:** Để trống `TRACKING_MQTT_USERNAME/PASSWORD` là **đúng** với `docker-compose.prod.yml` (fallback dynsec admin). Không phải nguyên nhân chính sau khi env trong container `ventourkid-api` đã đúng.

#### Cách sửa (VPS — đã áp dụng)

Tạo lại truststore bằng **keytool** (Java hiểu đúng `trustedCertEntry`):

```bash
VOLUME=$(docker volume ls -q | grep mqtt_certs | head -1)
PASS=$(grep '^MQTT_TLS_TRUSTSTORE_PASSWORD=' .env | cut -d= -f2-)

docker run --rm -v "$VOLUME:/certs" eclipse-temurin:17-jre bash -c "
  rm -f /certs/truststore.p12
  keytool -importcert -noprompt -alias ventourkids-mqtt-ca \
    -file /certs/ca.crt \
    -keystore /certs/truststore.p12 \
    -storetype PKCS12 \
    -storepass \"$PASS\"
  keytool -list -keystore /certs/truststore.p12 -storetype PKCS12 -storepass \"$PASS\"
"

docker compose -f docker-compose.prod.yml restart ventourkid-api
```

Kỳ vọng: `Keystore contains 1 entry` (`ventourkids-mqtt-ca`).

Sau đó log Mosquitto phải thấy:

```text
New client connected from 172.18.0.x as ventourkids-api-tracking-ingestion ...
New client connected from 172.18.0.x as ventourkids-api-provisioner-...
```

#### Cách sửa (repo — cần deploy)

1. **`mosquitto/Dockerfile.init`:** cài `openjdk17-jre-headless` để có `keytool`.
2. **`mosquitto/init/init.sh`:** thay `openssl pkcs12 -nokeys` bằng `keytool -importcert`.
3. **`MqttSslSupport`:** load truststore qua `SSLContext` + `setSocketFactory` (ổn định hơn IBM `com.ibm.ssl.*` trên OpenJDK); nếu `.p12` rỗng thì fallback đọc `ca.crt`.
4. **Log sync:** kèm `cause` gốc thay vì chỉ message ngoài.

**Cảnh báo:** Nếu `mqtt-init` chạy lại với script openssl cũ, có thể **ghi đè** truststore về 0 entries. Phải deploy image/script init dùng keytool trước khi recreate stack.

---

### 3.3. Lỗi D — `addClientRole: Internal error`

#### Triệu chứng (sau khi TLS đã OK)

```text
GPS broker synchronization failed for device VTK-GPS-01:
Mosquitto rejected command addClientRole: Internal error
```

Nhiều client `ventourkids-api-provisioner-<uuid>` connect/disconnect liên tục (HTTP retry + `scheduling-1` worker).

#### Nguyên nhân

1. Mosquitto dynsec: khi **gắn lại role đã có trên client**, `dynsec_rolelist__client_add` fail và reply **`Internal error`** (không phải `"already exists"`).
2. Luồng cũ: `createClient` (đã tồn tại) → `addClientRole` lại → fail → đánh dấu `FAILED` → worker retry → fail tiếp.
3. Race nhiều thread provision cùng lúc làm lỗi xuất hiện dày hơn.

Kiểm chứng thực tế:

```text
Username: device_vtk-gps-01
Clientid: client_vtk-gps-01
Roles:    ventourkids-gps-telemetry (priority: 10)

Username: device_vtk-gps-02
Clientid: client_vtk-gps-02
Roles:    ventourkids-gps-telemetry (priority: 10)
```

→ **Provision MQTT đã thành công**; chỉ logic sync/status bị lệch.

#### Cách sửa (code — cần deploy)

Trong `MosquittoDynamicSecurityClient`:

- `synchronized` quanh thao tác dynsec.
- `ensureClientHasDeviceRole`: nếu đã có role (`getClient`) thì bỏ qua; nếu `addClientRole` trả Internal error / already exists thì `getClient` lại và coi thành công khi role đã có.

#### Cách xử lý tạm trên VPS (không đợi deploy)

Nếu `getClient` đã có role, cập nhật DB cho sạch UI:

```sql
UPDATE gps_device_credentials
SET broker_sync_status = 'SYNCED',
    broker_sync_next_attempt_at = NULL,
    broker_synced_at = NOW()
WHERE mqtt_username IN ('device_vtk-gps-01', 'device_vtk-gps-02')
  AND status = 'ACTIVE';

UPDATE gps_devices
SET provisioning_status = 'READY',
    broker_sync_error = NULL
WHERE device_code IN ('VTK-GPS-01', 'VTK-GPS-02');
```

---

### 3.4. Lỗi E (phụ) — `Connection Refused: not authorised` khi test tay

#### Triệu chứng

```bash
docker compose exec mqtt mosquitto_sub ... -u "$MQTT_DYNSEC_ADMIN_USERNAME" -P "$MQTT_DYNSEC_ADMIN_PASSWORD"
# → not authorised
```

#### Nguyên nhân thường gặp

1. **Shell host expand biến trước:** `$MQTT_DYNSEC_*` lấy từ host (có thể rỗng), không phải env trong container.
2. **Password drift:** đổi `MQTT_DYNSEC_ADMIN_PASSWORD` trong `.env` sau khi volume dynsec đã init — Mosquitto vẫn giữ hash cũ.

#### Cách kiểm tra đúng

```bash
# Env trong container
docker compose -f docker-compose.prod.yml exec mqtt env | grep MQTT_DYNSEC

# Sub với biến của container
docker compose -f docker-compose.prod.yml exec mqtt sh -c \
  'mosquitto_sub -h localhost -p 8883 --cafile /mosquitto/certs/ca.crt --insecure \
   -u "$MQTT_DYNSEC_ADMIN_USERNAME" -P "$MQTT_DYNSEC_ADMIN_PASSWORD" \
   -t "\$SYS/broker/uptime" -C 1 -W 5'
```

Thành công trả về uptime (ví dụ `332266 seconds`).

Nếu vẫn not authorised: chỉ reset volume dynsec (mất MQTT users đã tạo) hoặc đổi password admin bằng `mosquitto_ctrl` cho khớp `.env`.

---

## 4. Checklist vận hành / phòng ngừa

1. **Truststore:** sau mỗi lần `mqtt-init`, chạy `keytool -list` — phải ≥ 1 entry.
2. **Không dùng** `openssl pkcs12 -nokeys` làm Java truststore nếu chưa verify bằng keytool.
3. **Rotate credential:** luôn null `mqtt_client_id` / `mqtt_username` trên bản ghi không còn ACTIVE trước khi insert mới.
4. **Dynsec:** coi `addClientRole` + “Internal error” là có thể idempotent; luôn `getClient` xác nhận.
5. **Log:** không nuốt `getCause()` khi sync fail.
6. Deploy đồng bộ: image `ventourkid-api` + image/script `mqtt-init` (keytool).

---

## 5. File / thay đổi code liên quan

| File | Thay đổi |
|------|----------|
| `DeviceRegistryService.java` | Clear MQTT id/username khi `ROTATED` |
| `MosquittoDynamicSecurityClient.java` | SSLSocketFactory, lock, idempotent `addClientRole`, message lỗi chi tiết hơn |
| `MqttSslSupport.java` | Load PKCS12/PEM; reject/fallback truststore rỗng |
| `MqttRuntimeConfig.java` | Dùng `MqttSslSupport` cho ingestion MQTT |
| `BrokerProvisioningTransactionService.java` | Log kèm chuỗi cause |
| `mosquitto/init/init.sh` | Tạo truststore bằng `keytool` |
| `mosquitto/Dockerfile.init` | Thêm OpenJDK JRE cho `keytool` |

---

## 6. Trạng thái hiện tại (sau xử lý VPS)

| Hạng mục | Trạng thái |
|----------|------------|
| Dynsec admin login | OK |
| Truststore Java (1 CA entry) | OK (sửa tay bằng keytool trên volume) |
| API TLS → Mosquitto | OK (ingestion + provisioner connected) |
| MQTT clients GPS-01/02 + role | OK trên broker |
| UI/`BROKER_SYNC_FAILED` | Có thể còn lệch cho đến deploy fix idempotent hoặc SQL update |
| Persist truststore qua lần `mqtt-init` sau | Cần deploy script keytool |

---

## 7. Lệnh chẩn đoán nhanh (tham chiếu)

```bash
# Env API
docker compose -f docker-compose.prod.yml exec ventourkid-api env | grep -E 'TRACKING_MQTT_|TRACKING_BROKER|MQTT_DYNSEC|TRUST_STORE'

# Truststore
docker compose -f docker-compose.prod.yml exec ventourkid-api sh -c \
  'keytool -list -keystore /run/mqtt-certs/truststore.p12 -storetype PKCS12 -storepass "$TRACKING_MQTT_TRUST_STORE_PASSWORD"'

# Client dynsec
docker compose -f docker-compose.prod.yml exec mqtt sh -c \
  'mosquitto_ctrl -h localhost -p 8883 --cafile /mosquitto/certs/ca.crt --insecure \
   -u "$MQTT_DYNSEC_ADMIN_USERNAME" -P "$MQTT_DYNSEC_ADMIN_PASSWORD" \
   dynsec getClient device_vtk-gps-01'

# Log
docker compose -f docker-compose.prod.yml logs mqtt --since 5m | grep -E '172\.18\.|OpenSSL|connected|error'
docker compose -f docker-compose.prod.yml logs ventourkid-api --since 5m | grep -i broker
```

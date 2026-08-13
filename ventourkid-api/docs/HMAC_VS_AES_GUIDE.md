# HMAC khác gì AES? Áp dụng trong VentourKids

## Câu trả lời ngắn để trình bày

> HMAC và AES giải quyết hai mục tiêu khác nhau. HMAC không mã hóa dữ liệu; nó tạo mã kiểm tra để server biết payload có bị sửa hay không và có được tạo bởi bên giữ secret hay không. AES là thuật toán mã hóa; nó biến plaintext thành ciphertext để người không có key không đọc được dữ liệu. Trong VentourKids, telemetry GPS được ký HMAC-SHA256 để xác thực từng gói tin, còn TLS mã hóa đường truyền. AES-GCM được dùng để mã hóa dữ liệu PII trong roster khi lưu ở database.

## 1. So sánh trực tiếp

| Tiêu chí | HMAC-SHA256 | AES-GCM |
| --- | --- | --- |
| Loại kỹ thuật | Message Authentication Code (MAC) | Symmetric authenticated encryption (AEAD) |
| Có che giấu nội dung không? | Không. Payload vẫn là plaintext. | Có. Chỉ người có AES key mới đọc được plaintext. |
| Phát hiện bị sửa dữ liệu? | Có; HMAC sai khi dữ liệu hoặc key không đúng. | Có; GCM authentication tag sai thì decrypt thất bại. |
| Xác thực nguồn gốc theo shared secret? | Có; chỉ bên có HMAC secret mới tạo MAC đúng. | Có tính integrity khi decrypt, nhưng mọi bên có cùng AES key đều có thể encrypt lại. |
| Có decrypt được không? | Không có khái niệm decrypt. HMAC là một chiều. | Có; dùng cùng secret key và IV/nonce đúng. |
| Kết quả | Một tag/chữ ký MAC, ví dụ Base64URL. | Ciphertext kèm IV và GCM tag, thường Base64 để lưu/truyền. |
| Dùng trong VentourKids | Ký telemetry GPS protocol v2. | Mã hóa PII roster tại rest. |

Không nên nói “HMAC mã hóa GPS”. Câu đúng là: **HMAC ký/xác thực GPS; TLS mã hóa GPS khi truyền; AES-GCM mã hóa PII khi lưu.**

## 2. HMAC hoạt động thế nào

Với payload canonical `M` và secret riêng của thiết bị `K`:

```text
tag = HMAC-SHA256(K, M)
```

Thiết bị gửi cả `M` (dưới dạng JSON telemetry) và `tag` (field `signature`). Backend đã lưu secret của credential thiết bị sẽ:

1. Tự dựng lại cùng canonical payload `M`.
2. Tính `expectedTag = HMAC-SHA256(K, M)`.
3. So sánh `expectedTag` với `signature` bằng constant-time comparison.
4. Từ chối nếu không khớp.

Nếu attacker đổi `latitude` từ `10.7769` thành `11.0000`, canonical payload đổi. Chữ ký cũ không còn khớp. Attacker không thể tạo chữ ký mới nếu không có device secret.

### HMAC không che nội dung

Ví dụ sau có HMAC hợp lệ nhưng không mã hóa:

```json
{
  "latitude": 10.7769,
  "longitude": 106.7009,
  "nonce": "random-value",
  "signature": "HMAC-tag"
}
```

Nếu gửi qua kết nối không mã hóa, người nghe lén vẫn đọc được latitude/longitude. Vì vậy telemetry cần TLS bên ngoài HMAC.

## 3. AES-GCM hoạt động thế nào

AES là block cipher đối xứng: cùng key dùng để encrypt và decrypt. VentourKids dùng `AES/GCM/NoPadding`, trong đó GCM cung cấp đồng thời:

- **Confidentiality**: che plaintext, ví dụ họ tên học sinh.
- **Integrity/authenticity tag**: phát hiện ciphertext bị thay đổi.

Với AES-GCM, mỗi lần encrypt phải tạo IV/nonce mới, không lặp lại với cùng AES key. Code roster hiện tạo IV ngẫu nhiên 12 bytes (`SecureRandom`) và GCM tag 128 bits.

```text
iv = secureRandom(12 bytes)
ciphertextAndTag = AES-GCM-Encrypt(key, iv, plaintext)
storedValue = Base64(iv || ciphertextAndTag)
```

Khi đọc DB:

```text
iv, ciphertextAndTag = Base64Decode(storedValue)
plaintext = AES-256-GCM-Decrypt(key, iv, ciphertextAndTag)
```

Nếu IV, ciphertext hoặc GCM tag bị sửa, decrypt sẽ thất bại; ứng dụng không được trả về plaintext giả.

## 4. Vì sao telemetry dùng HMAC thay vì tự AES payload?

Telemetry cần ba thứ:

1. Đường truyền kín: TLS đáp ứng.
2. Xác thực gói tin độc lập: HMAC với secret riêng từng device đáp ứng.
3. Chống replay/duplicate: nonce + timestamp + unique nonce trong DB đáp ứng.

Nếu tự AES payload GPS ở firmware, backend vẫn phải biết key để decrypt, phải quản lý IV/nonce AES, key rotation và lỗi decrypt. Đồng thời TLS đã mã hóa phần truyền. Với mục tiêu hiện tại, HMAC cho một contract gọn hơn để server kiểm tra dữ liệu do đúng thiết bị tạo ra, còn TLS bảo mật vị trí trên đường truyền.

Đây là defense in depth:

```text
Canonical telemetry --HMAC--> authenticated payload
Authenticated payload --TLS--> encrypted network traffic
```

Khi broker TLS-terminate, broker/backend mới nhìn thấy JSON. HMAC vẫn hữu ích vì nó phát hiện JSON bị thay đổi sau điểm TLS termination, hoặc payload được bơm qua một đường ingest khác mà không có device secret.

## 5. Liên hệ với codebase hiện tại

| Vị trí | Cơ chế | Ý nghĩa |
| --- | --- | --- |
| `TelemetrySignatureVerifier.java` | `HmacSHA256` | Tạo/verify `signature` từ canonical telemetry v2. |
| `TelemetryIngestService.java` | nonce hash, timestamp, device credential | Chặn duplicate/replay, từ chối credential không hợp lệ và kiểm tra thời gian. |
| `mosquitto.conf` | TLS 1.2 + MQTT credentials/ACL | Mã hóa kết nối MQTT và giới hạn topic thiết bị được publish. |
| `AesStringConverter.java` | `AES/GCM/NoPadding` | Mã hóa string PII roster trước khi ghi database. |
| `VENTOURKIDS_ROSTER_ENCRYPTION_KEY` | AES key Base64 | Key mã hóa roster; phải decode ra 16, 24 hoặc 32 bytes. |

GPS HMAC secret và roster AES key là hai loại secret khác nhau. Không được tái sử dụng một key cho cả hai mục đích.

## 6. HMAC, AES và TLS không thay thế nhau

| Câu hỏi bảo mật | Cơ chế chính |
| --- | --- |
| Người trên mạng có đọc được vị trí GPS không? | TLS. |
| Bản tin GPS có bị sửa hoặc giả mạo không? | HMAC-SHA256 + device credential + ACL. |
| Có ai phát lại cùng bản tin GPS không? | Nonce unique + timestamp; QoS 1 duplicate cũng được xử lý bằng nonce. |
| DB bị đọc trộm có thấy PII roster plaintext không? | AES-GCM at rest, nếu AES key không bị lộ. |
| Một request API có quyền dùng dữ liệu không? | Authentication/authorization; crypto không thay thế phân quyền. |

Ví dụ sai thường gặp:

- “Có AES rồi nên không cần TLS.” Sai: dữ liệu còn metadata, key exchange và nhiều endpoint; TLS vẫn cần để bảo vệ đường truyền.
- “Có TLS rồi nên không cần HMAC.” Chưa đủ: TLS bảo vệ kết nối, còn HMAC buộc từng payload phải chứng minh nó do credential thiết bị tạo ra và vẫn kiểm tra được sau TLS termination.
- “HMAC có thể decrypt.” Sai: HMAC không encrypt/decrypt.
- “AES-GCM giống digital signature.” Không chính xác: AES và HMAC đều dùng shared secret; chúng không tạo non-repudiation như chữ ký bất đối xứng RSA/ECDSA.

## 7. Quy tắc quản lý key

1. Mỗi GPS credential có HMAC secret riêng; revoke/rotate khi nghi lộ.
2. `VENTOURKIDS_ROSTER_ENCRYPTION_KEY` là Base64 của 16/24/32 bytes; dùng 32 bytes khi có thể.
3. Đặt secrets trong GitLab protected/masked File/variable hoặc secret manager, không commit `.env`.
4. Không log plaintext roster, HMAC secret, AES key, MQTT password, canonical payload đầy đủ hay signed payload trong production.
5. Khi đổi AES key phải có migration/key-rotation plan để vẫn decrypt dữ liệu cũ; không thay key tùy ý rồi restart.
6. Không tái sử dụng HMAC device secret làm AES key, JWT secret hay MQTT password.

## 8. Kết luận

HMAC trả lời: “Dữ liệu này có đúng do bên biết secret tạo ra, và có bị thay đổi không?”

AES trả lời: “Dữ liệu này có bị người không có key đọc được không?”

Trong VentourKids, dùng đúng tổ hợp là: **TLS cho dữ liệu GPS đang truyền, HMAC-SHA256 cho tính xác thực/toàn vẹn telemetry, nonce/timestamp cho replay, và AES-GCM cho PII roster lưu trong database.**

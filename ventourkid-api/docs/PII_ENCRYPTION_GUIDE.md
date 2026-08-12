# Mã hóa dữ liệu PII trong VentourKids

## 1. Tóm tắt để trình bày

> Dữ liệu PII nhạy cảm của roster như họ tên, ngày sinh, thông tin phụ huynh, ghi chú và hồ sơ dị ứng/bệnh nền được mã hóa at-rest bằng AES-GCM trước khi ghi vào PostgreSQL. Mỗi lần mã hóa tạo IV ngẫu nhiên mới; database lưu Base64 của `IV || ciphertext || GCM authentication tag`. Khi đọc qua JPA converter, ứng dụng mới giải mã bằng key lấy từ biến môi trường. Vì vậy việc đọc trực tiếp database hoặc backup không cho thấy plaintext nếu không có key. Mã hóa này không thay thế TLS, phân quyền hoặc quản lý secret.

## 2. PII là gì và dữ liệu nào đang được mã hóa

PII (Personally Identifiable Information) là dữ liệu có thể xác định hoặc liên kết đến một cá nhân. Trong hệ thống trẻ em, các trường như tên, ngày sinh, số điện thoại/email phụ huynh và thông tin y tế là dữ liệu nhạy cảm.

Các entity roster hiện dùng `@Convert(converter = AesStringConverter.class)` để mã hóa trước khi ghi DB:

| Nhóm                   | Trường mã hóa at-rest                                                                                                                                                                  |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Học sinh               | `full_name_encrypted`, `date_of_birth_encrypted`, `parent_name_encrypted`, `parent_phone_encrypted`, `parent_email_encrypted`, `notes_encrypted`                               |
| Người đi kèm        | `full_name_encrypted`, `phone_encrypted`, `email_encrypted`                                                                                                                          |
| Hồ sơ y tế học sinh | `food_allergies_encrypted`, `other_allergies_encrypted`, `chronic_conditions_encrypted`, `medications_encrypted`, `dietary_restrictions_encrypted`, `emergency_note_encrypted` |

Tên cột có hậu tố `_encrypted` là ciphertext Base64, không phải plaintext. Một số trường `*_masked` tồn tại cho hiển thị tối thiểu, ví dụ che một phần tên/số điện thoại. Masking giúp giảm lộ trên UI nhưng **không phải mã hóa** và không được coi là thay thế encryption.

## 3. Cơ chế kỹ thuật hiện có

Converter [AesStringConverter.java](../src/main/java/com/ventourkids/features/roster/service/AesStringConverter.java) dùng:

```text
Cipher: AES/GCM/NoPadding
IV:     12 bytes, sinh mới bằng SecureRandom cho mỗi lần encrypt
Tag:    128 bits (GCM authentication tag)
Key:    Base64 decode thành 16, 24 hoặc 32 bytes
```

AES-GCM là authenticated encryption, tức là một lần xử lý có hai kết quả bảo vệ:

- **Confidentiality**: người không có AES key không đọc được PII.
- **Integrity**: sửa ciphertext, IV hoặc authentication tag sẽ làm decrypt thất bại; ứng dụng không nên dùng dữ liệu đó.

### GCM là gì

GCM là viết tắt của **Galois/Counter Mode**. Đây là một mode dùng AES để vừa mã hóa vừa xác thực dữ liệu trong cùng một thiết kế; tên đầy đủ của cơ chế trong code là `AES/GCM/NoPadding`.

Tách đơn giản:

- **AES** là thuật toán khối tạo nền tảng mã hóa đối xứng.
- Phần **Counter Mode** tạo luồng mã hóa từ AES và IV để che plaintext thành ciphertext.
- Phần **Galois** tính authentication tag trên dữ liệu được bảo vệ để phát hiện thay đổi.

Do đó GCM thuộc nhóm AEAD (Authenticated Encryption with Associated Data). Trong converter hiện tại, code không truyền AAD (additional authenticated data), nên GCM xác thực IV/ciphertext/tag của payload PII. Nếu sau này có AAD như `tenantId|recordId|fieldName`, AAD sẽ được xác thực nhưng không bị mã hóa; hai phía phải cung cấp đúng AAD khi encrypt và decrypt.

### GCM authentication tag là gì

GCM authentication tag, thường gọi ngắn là **tag**, là một giá trị xác thực do GCM sinh ra trong lúc encrypt. Tag không phải AES key, không phải IV, không phải password, và cũng không phải digital signature công khai.

Về khái niệm:

```text
encrypt(key, IV, plaintext) -> ciphertext + tag
decrypt(key, IV, ciphertext + tag) -> plaintext hoặc lỗi xác thực
```

Tag ràng buộc với key, IV, ciphertext và AAD (nếu có). Nếu attacker thay một byte trong ciphertext, dùng IV khác, cắt tag, hoặc gửi tag từ bản ghi khác, backend không thể tạo tag khớp và decrypt phải fail.

Code hiện đặt `TAG_BITS = 128`, nghĩa là tag dài 128 bits = 16 bytes. Java `Cipher.doFinal(...)` khi encrypt trả về `ciphertext || tag` trong một mảng bytes. Vì vậy converter không tách tag thành cột riêng; nó lưu:

```text
Base64( IV_12_bytes || ciphertext || GCM_tag_16_bytes )
```

Khi decrypt, converter lấy 12 bytes đầu làm IV và gửi toàn bộ phần còn lại, gồm ciphertext + tag, vào `cipher.doFinal(...)`. Thư viện Java tự kiểm tra tag trước khi trả plaintext. Nếu tag không hợp lệ, kết quả phải là lỗi authentication/decryption, không có plaintext tin cậy.

### Ví dụ minh họa tag phát hiện can thiệp

```text
Record gốc:
  IV = iv-1
  ciphertext = C1
  tag = T1
  decrypt(key, iv-1, C1 || T1) -> "Nguyễn Văn A"

Attacker đổi một byte C1 thành C1':
  decrypt(key, iv-1, C1' || T1) -> authentication failure

Attacker thay tag bằng T2 của record khác:
  decrypt(key, iv-1, C1 || T2) -> authentication failure
```

Đây là lý do GCM tốt hơn các mode mã hóa cũ chỉ che dữ liệu mà không kiểm tra integrity. Không được bắt exception GCM rồi trả ciphertext/chuỗi rỗng như thể đó là dữ liệu hợp lệ; cần ghi nhận lỗi theo chính sách an toàn và điều tra corruption hoặc key mismatch.

Luồng khi ghi dữ liệu:

```text
Plaintext PII
  -> tạo IV ngẫu nhiên 12 bytes
  -> AES-GCM encrypt bằng roster key
  -> ciphertext có kèm GCM tag
  -> ghép IV || ciphertextAndTag
  -> Base64
  -> PostgreSQL column *_encrypted
```

Luồng khi đọc dữ liệu:

```text
PostgreSQL Base64 value
  -> Base64 decode
  -> tách 12-byte IV và ciphertextAndTag
  -> AES-GCM decrypt bằng cùng roster key
  -> plaintext chỉ trong process API khi nghiệp vụ được phép dùng
```

Base64 chỉ là encoding để lưu bytes vào cột text; Base64 **không phải** mã hóa.

### Luồng mã hóa at-rest từng bước

Ví dụ hệ thống nhận thông tin roster sau từ API đã được HTTPS/TLS bảo vệ:

```text
fullName = "Nguyễn Văn A"
```

Luồng mã hóa khi JPA ghi entity xuống PostgreSQL:

```text
1. Controller/service nhận plaintext trong RAM API:
   "Nguyễn Văn A"

2. JPA gọi AesStringConverter.convertToDatabaseColumn(fullName).

3. Converter lấy roster AES key từ VENTOURKIDS_ROSTER_ENCRYPTION_KEY.
   Key được Base64-decode thành bytes; key không ghi xuống DB cùng dữ liệu.

4. Converter sinh IV 12 bytes mới:
   iv = SecureRandom.nextBytes(12)
   Ví dụ minh họa: [A1 B2 C3 ...]  # không phải giá trị thật

5. Converter mã hóa:
   encrypted = AES-GCM-Encrypt(key, iv, UTF8("Nguyễn Văn A"))
   encrypted gồm ciphertext + GCM authentication tag 16 bytes.

6. Converter ghép bytes và Base64 encode:
   dbValue = Base64(iv || ciphertext || tag)
   Ví dụ minh họa: "QWJjMTIzLi4uY2lwaGVydGV4dC4uLnRhZw=="

7. PostgreSQL chỉ lưu dbValue vào booking_roster_students.full_name_encrypted.
   Không lưu "Nguyễn Văn A" trong cột encrypted.
```

```text
HTTPS request plaintext inside API RAM
          |
          v
  AES-GCM(key, random IV)
          |
          v
 Base64(IV || ciphertext || tag)
          |
          v
 PostgreSQL / encrypted backup
```

Luồng giải mã diễn ra khi một nghiệp vụ được cấp quyền đọc entity:

```text
1. PostgreSQL trả Base64 value từ cột *_encrypted.
2. JPA gọi AesStringConverter.convertToEntityAttribute(dbValue).
3. Converter Base64-decode thành raw bytes.
4. Converter lấy 12 bytes đầu làm IV; phần còn lại là ciphertext || tag.
5. Converter dùng cùng roster AES key gọi AES-GCM decrypt.
6. GCM kiểm tra tag. Nếu tag sai hoặc key/IV sai -> decrypt fail, không có plaintext.
7. Nếu hợp lệ -> API có plaintext "Nguyễn Văn A" trong RAM để trả về
   cho luồng nghiệp vụ đã qua authorization.
```

Ví dụ này là luồng **at-rest** vì bước AES-GCM bảo vệ giá trị khi nó nằm trong DB/backup. HTTPS/TLS vẫn là lớp riêng để bảo vệ lúc client gửi `fullName` tới API và khi API trả dữ liệu về client.

### IV là gì và vì sao AES-GCM cần IV

IV (Initialization Vector) là giá trị đầu vào bổ sung cho mỗi lần mã hóa. Có thể hình dung AES key là “chìa khóa lâu dài”, còn IV là “số phiên” dành riêng cho **một lần encrypt**. IV khiến cùng một plaintext mã hóa nhiều lần bằng cùng key vẫn tạo ciphertext khác nhau.

Ví dụ nếu không có IV mới, cùng tên `Nguyễn Văn A` luôn cho cùng ciphertext. Người có DB có thể nhận ra hai hàng có cùng tên, dù chưa decrypt được. Với IV ngẫu nhiên mới, ciphertext không thể hiện trực tiếp rằng hai plaintext giống nhau.

Với AES-GCM, yêu cầu quan trọng nhất là: **không tái sử dụng cùng IV với cùng AES key**. IV không cần bí mật và được lưu cùng ciphertext, nhưng phải unique với key đó.

| Thuộc tính                       | IV AES-GCM trong code hiện tại                                               |
| ---------------------------------- | ------------------------------------------------------------------------------ |
| Kích thước                      | 12 bytes (96 bits), là kích thước khuyến nghị/phổ biến cho GCM.        |
| Cách sinh                         | `SecureRandom.nextBytes(iv)` cho mỗi giá trị PII được encrypt.         |
| Có được lưu DB không?        | Có, đặt ở đầu payload trước ciphertext/tag.                            |
| Có phải giữ bí mật không?    | Không; attacker biết IV vẫn không decrypt được nếu không có AES key. |
| Có được tái sử dụng không? | Không, với cùng AES key. Đây là điều kiện an toàn bắt buộc.        |

Định dạng payload thực tế trong converter:

```text
storedValue = Base64( IV_12_bytes || ciphertext_and_GCM_tag )
```

Khi decrypt, converter Base64-decode, lấy đúng 12 bytes đầu làm IV và truyền phần còn lại (ciphertext kèm authentication tag) vào `AES/GCM/NoPadding`. Vì IV nằm trong payload, API không cần một bảng IV riêng hoặc secret IV khác.

```text
Encrypt:
  iv = SecureRandom(12 bytes)             # mới mỗi lần
  encrypted = AES-GCM(key, iv, plaintext) # encrypted chứa ciphertext + tag
  dbValue = Base64(iv || encrypted)

Decrypt:
  raw = Base64Decode(dbValue)
  iv = raw[0..11]
  encrypted = raw[12..end]
  plaintext = AES-GCM-Decrypt(key, iv, encrypted)
```

### Hậu quả nếu reuse IV

Reuse IV với cùng key trong GCM là lỗi nghiêm trọng. Nó có thể làm lộ quan hệ giữa plaintext/ciphertext và làm suy yếu hoặc phá vỡ bảo đảm integrity của GCM, khiến attacker có cơ hội tạo ciphertext/tag giả. Vì rủi ro này, không được tự thay `SecureRandom` bằng timestamp ngắn, counter bị reset khi restart, UUID cắt ngắn hoặc IV hardcode.

Khi key rotation sang AES key mới, không được suy luận rằng có thể reuse IV cũ một cách tùy tiện; thực hành an toàn vẫn là sinh IV ngẫu nhiên mới cho mỗi bản ghi re-encrypt.

### Ciphertext là gì

**Ciphertext** là dữ liệu sau khi plaintext đã được AES mã hóa. Nó là bytes nhìn như ngẫu nhiên, không đọc được bằng mắt và không thể biến về plaintext chỉ bằng Base64 decode. Muốn decrypt ciphertext cần đúng AES key, đúng IV và GCM authentication tag còn nguyên vẹn.

Ví dụ khái niệm:

```text
plaintext:  Nguyễn Văn A
AES-GCM:    key + IV + plaintext
ciphertext: 8f 4a 19 ... (bytes không có ý nghĩa đọc trực tiếp)
DB value:   Base64(IV || ciphertext || GCM tag)
```

Giá trị Base64 trong cột `*_encrypted` là biểu diễn text của **toàn bộ binary payload**, không chỉ ciphertext. Nó gồm ba phần:

```text
|<---- 12 bytes ---->|<------- variable length ------->|<-- 16 bytes -->|
           IV                    ciphertext                GCM tag
```

- **Ciphertext**: phần che nội dung PII; độ dài thường gần bằng plaintext theo bytes.
- **IV**: giúp cùng plaintext không tạo ra cùng ciphertext; không bí mật.
- **GCM tag**: mã kiểm tra integrity do AES-GCM tạo ra; code nhận tag nằm kèm cuối output của `cipher.doFinal`.
- **Base64**: chỉ chuyển payload binary thành chữ để lưu cột text; ai cũng decode Base64 được, nhưng không decrypt được ciphertext nếu không có key.

Nếu attacker đổi một byte bất kỳ trong ciphertext, IV hoặc GCM tag, `AES-GCM-Decrypt` sẽ xác thực tag thất bại và không trả plaintext. Không được cố "sửa cho đọc được" hoặc bỏ qua lỗi đó, vì đây là tín hiệu dữ liệu bị corrupt/tampered hoặc dùng nhầm key.

Ciphertext không hỗ trợ tìm kiếm SQL theo plaintext. Ví dụ `WHERE full_name_encrypted = 'Nguyễn Văn A'` là sai cả vì DB không có plaintext lẫn vì IV ngẫu nhiên khiến hai lần mã hóa cùng tên cho ciphertext khác nhau. Khi cần hiển thị/tìm kiếm, phải decrypt trong lớp ứng dụng sau authorization hoặc thiết kế index bảo mật riêng có đánh giá rủi ro.

### Phân biệt các giá trị dễ nhầm

| Giá trị    | Dùng cho                         | Có bí mật?            | Quy tắc chính                                      |
| ------------ | --------------------------------- | ------------------------ | ---------------------------------------------------- |
| AES key      | Encrypt/decrypt PII               | Có                      | Giữ trong secret manager/env, xoay theo quy trình. |
| IV AES-GCM   | Làm mỗi lần encrypt khác nhau | Không                   | Unique cho mỗi encryption với cùng key.           |
| GCM tag      | Phát hiện ciphertext bị sửa   | Không                   | Không được sửa/cắt bỏ.                        |
| GPS nonce    | Chống replay telemetry           | Không                   | Mới cho mỗi telemetry; nằm trong HMAC.            |
| TLS nonce/IV | Bảo vệ record TLS               | Do TLS library quản lý | Không tự quản lý trong application.              |

## 4. Cấu hình key trên production

Compose production yêu cầu cả hai biến sau để API khởi động:

```env
APP_ENCRYPTION_KEY=<base64-key>
VENTOURKIDS_ROSTER_ENCRYPTION_KEY=<base64-key>
```

`VENTOURKIDS_ROSTER_ENCRYPTION_KEY` là key ưu tiên cho roster. `APP_ENCRYPTION_KEY` là fallback/compatibility theo cấu hình ứng dụng, nhưng production nên set rõ key roster riêng thay vì dựa vào fallback.

Tạo AES-256 key mới bằng lệnh sau tại môi trường an toàn, rồi lưu **nguyên chuỗi output Base64** vào secret manager/GitLab protected variable:

```bash
openssl rand -base64 32
```

Không dùng password tự gõ, UUID ngắn, JWT secret, MQTT password hoặc HMAC secret GPS làm AES key. Code chỉ nhận key Base64 decode được thành 16, 24 hoặc 32 bytes; ưu tiên 32 bytes (AES-256).

### Lưu secret đúng cách

1. Lưu key trong GitLab protected/masked **File variable** hoặc secret manager; không commit `.env` thật.
2. Pipeline chỉ copy file `.env` đã bảo vệ lên VPS với quyền đọc hạn chế cho deployment user.
3. Không in `.env`, `docker inspect`, key hay decrypted PII vào log CI, screenshot hoặc tài liệu công khai.
4. Chỉ các container thật sự cần decrypt PII mới nhận encryption key. Không truyền toàn bộ `.env` cho service không cần key.

## 5. Ví dụ khái niệm

Giả sử plaintext là:

```text
Nguyễn Văn A
```

Mỗi lần lưu, code tạo IV khác nhau. Vì thế cùng một plaintext có thể cho ciphertext Base64 khác nhau:

```text
QmFzZTY0RW5jb2RlZElWQW5kQ2lwaGVydGV4dDE=
QW5vdGhlckJhc2U2NEVuY29kZWRWYWx1ZTI=
```

Đây là hành vi đúng của AES-GCM khi IV thay đổi; không dùng ciphertext để so sánh trực tiếp “hai tên có giống nhau không”. Nếu cần tìm kiếm/dedup theo PII, phải thiết kế một chỉ mục tìm kiếm riêng có kiểm soát (ví dụ HMAC lookup key đã đánh giá rủi ro), không được tự đưa plaintext vào cột index/log.

## 6. Quan hệ giữa AES-GCM, TLS, HMAC và phân quyền

| Vấn đề                             | Cơ chế                              | Không giải quyết được                                       |
| ------------------------------------- | ------------------------------------- | ----------------------------------------------------------------- |
| DB backup bị đọc trộm             | AES-GCM at-rest                       | Người có AES key hoặc API quyền cao vẫn decrypt được.    |
| Dữ liệu truyền web/mobile/API      | HTTPS/TLS                             | Không quyết định người dùng có quyền xem PII hay không. |
| Telemetry GPS bị giả mạo/sửa      | HMAC-SHA256 + nonce + timestamp       | Không mã hóa nội dung GPS khi không có TLS.                 |
| Nhân viên xem sai dữ liệu trẻ em | RBAC/object-level authorization/audit | Không phải vấn đề chỉ giải bằng AES.                      |

Một API đang chạy có roster key sẽ decrypt PII khi code yêu cầu. Vì vậy server compromise hoặc tài khoản có quyền truy cập API vẫn là rủi ro; cần phối hợp least privilege, authorization, audit log, HTTPS, backup policy và secret management.

## 7. Key rotation: không đổi key tùy ý

Nếu thay `VENTOURKIDS_ROSTER_ENCRYPTION_KEY` rồi restart ngay, dữ liệu cũ mã hóa bằng key trước sẽ không decrypt được. Rotation cần kế hoạch:

1. Backup database và xác minh khôi phục được.
2. Tạo key mới trong secret manager, giữ key cũ trong phạm vi rotation được kiểm soát.
3. Deploy code/format hỗ trợ nhận diện key version hoặc decrypt thử key cũ rồi encrypt lại bằng key mới.
4. Re-encrypt theo batch có audit, retry, metrics và rollback plan.
5. Xác minh dữ liệu đọc được bằng key mới trước khi thu hồi key cũ.
6. Thu hồi quyền truy cập key cũ và cập nhật tài liệu vận hành.

Code converter hiện tại lưu `Base64(IV || ciphertextAndTag)` nhưng không lưu key version. Do đó key rotation nhiều version cần được thiết kế và kiểm thử trước; không có migration runtime tự động.

## 8. Lưu ý legacy plaintext và database

Converter có compatibility path: giá trị không giống encrypted Base64 có thể được trả về nguyên trạng để dữ liệu legacy không làm ứng dụng lỗi. Điều này không chứng minh tất cả hàng dữ liệu lịch sử đã được mã hóa.

Trước khi tuyên bố production PII encryption hoàn tất, cần kiểm tra môi trường non-production bằng cách:

1. Tạo mới roster/student/medical record qua API/UI.
2. Kiểm tra trực tiếp DB: các cột `*_encrypted` không chứa plaintext.
3. Xác minh API/JPA trả đúng plaintext cho người được phép.
4. Thay 1 byte ciphertext ở bản sao test và xác minh decrypt bị reject/fail.
5. Kiểm tra backup, export, logs và analytics không vô tình chứa plaintext.

Không chạy truy vấn decrypt, sửa ciphertext hoặc test corrupt data trực tiếp trên production.

## 9. Checklist triển khai VPS

- [ ] `VENTOURKIDS_ROSTER_ENCRYPTION_KEY` đã set, Base64 hợp lệ và decode thành 32 bytes nếu dùng AES-256.
- [ ] Key không xuất hiện trong Git, CI log, Docker image hoặc browser runtime config.
- [ ] API health/readiness đã kiểm tra sau deploy với dữ liệu test được phép.
- [ ] Backup DB được mã hóa theo chính sách hạ tầng và quyền truy cập backup bị giới hạn.
- [ ] Có tài liệu owner, chu kỳ rotation, quy trình incident khi key lộ.
- [ ] Các service AI/monitoring/export không nhận roster key nếu không cần decrypt PII.
- [ ] Quyền API, parent/field authorization và audit vẫn được test riêng với encryption.

## 10. Giới hạn cần nói trung thực

- Source code chứng minh các field được nêu dùng AES-GCM converter. Nó không tự chứng minh toàn bộ dữ liệu cũ, backups, logs hay bên thứ ba đều được mã hóa.
- AES-GCM bảo vệ dữ liệu at-rest khi AES key được giữ bí mật; không bảo vệ nếu attacker kiểm soát API đang chạy và đọc được environment/key.
- Một key chung cho toàn bộ roster là đơn giản để vận hành nhưng có blast radius lớn hơn envelope encryption/per-tenant keys. Đây là hướng nâng cấp, không phải trạng thái hiện có.
- Mã hóa không thay thế consent, phân quyền, retention hoặc quy trình xử lý sự cố.

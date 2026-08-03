# VentourKids InsightFace Service

> Current implementation note: use `booking_roster_students`,
> `face_embedding.roster_student_id`, `tour_media`, `media_face_matches`, and
> the existing `elasticsearch_sync_outbox`. Do not reintroduce the old
> `face_profile`, `face_sample`, `media_asset`, `media_face_detection`, or
> `media_student_match` branch for group-photo recognition.
> Shared face contract: `04-Implement/face-filter/KTBMS-FACE-MEDIA-SHARED-CORE.md`.

Service này dùng để phát hiện khuôn mặt, tạo embedding và đối chiếu học sinh trong ảnh chuyến đi.

InsightFace không lưu ảnh học sinh bên trong service. Ảnh được lưu ở S3, còn vector khuôn mặt dùng để so khớp được lưu trong database.

## Dữ Liệu Liên Quan

- `booking_roster_students`: danh sách học sinh.
- `parent_child_links`: link tài khoản cha/mẹ với học sinh.
- `child_consents`: consent của phụ huynh, ví dụ `FACE_ATTENDANCE`.
- `face_embedding`: vector khuôn mặt, trỏ trực tiếp tới `booking_roster_students.id`.
- `tour_media`: media chuyến đi đã upload.
- `media_face_matches`: kết quả nhận diện học sinh trong media.

## Shared Face Core

Attendance and group-photo recognition share the same face core:

```text
Face Profile + Face Embedding
  -> Same InsightFace ONNX Model
  -> Same Preprocessing + Normalization
  -> Same Similarity Evaluation
```

- Logical face profile is represented by `booking_roster_students` plus consent
  and enrollment state.
- Embeddings are stored in `face_embedding` and point to
  `booking_roster_students.id`.
- Mobile attendance uses local InsightFace-compatible ONNX inference.
- Group photos use the server AI worker with the same model/preprocessing
  contract.
- The logical `media_student_match` step is persisted in `media_face_matches`.

## API InsightFace

- `GET /health`: kiểm tra service.
- `POST /embed`: nhận ảnh khuôn mặt, trả embedding.
- `POST /recognize`: nhận ảnh media, detect mặt và tìm học sinh khớp.

Chạy local:

```bash
docker compose --profile face up --build insightface
```

Kiểm tra service từ máy host:

```bash
curl http://localhost:8088/health
```

Cấu hình Spring Boot khi chạy backend trực tiếp trên máy local:

```properties
INSIGHTFACE_ENABLED=true
INSIGHTFACE_BASE_URL=http://localhost:8088
INSIGHTFACE_DOCKER_BASE_URL=http://insightface:8088
INSIGHTFACE_FALLBACK_BASE_URLS=http://host.docker.internal:8088,http://localhost:8088
```

Khi backend chạy trong Docker Compose, `docker-compose.yml` tự override
`INSIGHTFACE_BASE_URL=http://insightface:8088`. Nếu service name không dùng
được vì InsightFace chạy ở compose project/container khác, backend sẽ fallback
qua `host.docker.internal:8088` rồi `localhost:8088`.

Ngưỡng liên quan:

- `INSIGHTFACE_CANDIDATE_THRESHOLD` mặc định `0.50`: dưới mức này coi là `UNKNOWN`, tránh gắn bừa người lạ vào học sinh gần nhất.
- `INSIGHTFACE_MATCH_THRESHOLD` mặc định `0.63`: backend dùng để phân biệt `MATCHED` và `LOW_CONFIDENCE`.

## Link Cha/Mẹ Với Học Sinh

Link tài khoản cha/mẹ với học sinh không tự đăng ký khuôn mặt.

Endpoint:

```text
POST /api/v1/parents/link-child/{studentId}
```

Luồng xử lý:

1. Parent chọn học sinh từ `booking_roster_students`.
2. API kiểm tra học sinh còn `ACTIVE`.
3. API tạo/cập nhật `parent_child_links`.
4. Lưu thông tin phụ huynh nhập: người giám hộ, quan hệ, số điện thoại, ghi chú.
5. Link có trạng thái `ACTIVE`.

Sau bước này parent xem được thông tin con. Muốn nhận diện khuôn mặt thì phải upload ảnh đăng ký ở bước tiếp theo.

## Đăng Ký Ảnh Khuôn Mặt

Endpoint:

```text
POST /api/v1/parents/children/{studentId}/face/samples/upload
```

Luồng xử lý:

1. Kiểm tra parent đã link `ACTIVE` với học sinh.
2. Kiểm tra/gán consent `FACE_ATTENDANCE = GRANTED`.
3. Validate ảnh: JPEG, PNG, WebP và tối đa 10MB.
4. Upload ảnh lên S3.
5. Lưu metadata ảnh vào `document_metadata`.
6. Gọi InsightFace `/embed` để detect mặt và tạo embedding.
7. Lưu URL ảnh đại diện vào `booking_roster_students.profile_image_url`.
8. Nếu có embedding hợp lệ, lưu vector vào `face_embedding.roster_student_id`.
Nếu ảnh không detect được mặt thì không có embedding để so khớp media. Học sinh chưa được xem là enroll khuôn mặt thành công.

## Nhận Diện Học Sinh Trong Media

Khi upload ảnh chuyến đi:

1. API lưu media lên S3 và tạo `tour_media`.
2. API publish `MEDIA_UPLOADED` vào `media.events` (logical alias
   `media.uploaded`).
3. Server AI Worker nhận event và tải ảnh từ S3.
4. Worker gọi InsightFace `/recognize`.
5. InsightFace detect tất cả khuôn mặt trong ảnh.
6. Mỗi khuôn mặt được chuyển thành embedding đã normalize.
7. Service query `face_embedding` bằng pgvector.
8. Chỉ so với `booking_roster_students` và `face_embedding` đang `ACTIVE`.
9. Luôn scope theo `tourId`; nếu có `groupId` thì dùng cột nhóm/lớp sẵn có.
10. Trả về ứng viên học sinh gần nhất nếu confidence đạt ngưỡng candidate.
11. Backend phân loại kết quả thành `MATCHED`, `LOW_CONFIDENCE`, hoặc `UNKNOWN`.
12. Worker lưu logical `media_student_match` vào `media_face_matches`.
13. Worker publish `MEDIA_FACE_PROCESSED`.
14. Trang duyệt media hiển thị học sinh được match.

So khớp vector:

```sql
ORDER BY fe.embedding <=> input_embedding
```

## Gọi Lại InsightFace

Nút **Gọi lại** ở trang duyệt media dùng để xử lý lại ảnh:

1. API set trạng thái media về `PROCESSING`.
2. API publish lại `MEDIA_UPLOADED` với `attempt` tăng thêm.
3. Server AI Worker tải lại ảnh media từ S3.
4. Worker xóa match cũ trong `media_face_matches`.
5. Worker gọi lại `/recognize`.
6. Worker lưu kết quả mới và publish `MEDIA_FACE_PROCESSED`.

Dùng khi vừa seed thêm embedding, sửa service, hoặc InsightFace lỗi tạm thời.

## Hướng Scale

Face processing for media should run async by default:

1. Upload media chỉ lưu S3 và DB.
2. API publish `MEDIA_UPLOADED` vào Kafka topic `media.events`.
3. Face worker đọc job.
4. Worker tải ảnh từ S3.
5. Worker gọi InsightFace hoặc chạy model.
6. Worker lưu `media_face_matches`.
7. Worker cập nhật `face_processing_status`.
8. UI poll/refetch trạng thái.

Lợi ích:

- Upload nhanh hơn.
- Retry dễ hơn.
- Scale ngang nhiều worker.
- Lỗi InsightFace không làm hỏng request upload.

## Luồng Kafka Chuẩn

Luồng này tách việc upload media khỏi việc nhận diện khuôn mặt.

### 1. Producer: API Upload Media

Khi người dùng upload ảnh chuyến đi:

1. API upload file lên S3.
2. API tạo record `tour_media`.
3. API set `face_processing_status = PROCESSING`.
4. API publish message vào Kafka topic `media.events` với event type:

```text
MEDIA_UPLOADED
```

Payload gợi ý:

```json
{
  "mediaId": "uuid",
  "tourId": "uuid",
  "schoolId": "uuid",
  "documentMetadataId": "uuid",
  "objectKey": "tour-media/...",
  "mediaType": "IMAGE",
  "requestedBy": "uuid",
  "requestedAt": "2026-07-12T12:00:00Z",
  "attempt": 1
}
```

### 2. Consumer: Face Worker

Face worker subscribe topic `media.events` và chỉ xử lý event type
`MEDIA_UPLOADED` cho media type `IMAGE`.

Luồng xử lý:

1. Nhận message từ Kafka.
2. Lock hoặc kiểm tra `tour_media.face_processing_status`.
3. Set trạng thái thành `PROCESSING`.
4. Tải ảnh từ S3 bằng `documentMetadataId` hoặc `objectKey`.
5. Gọi InsightFace `/recognize`.
6. Xóa match cũ của media nếu đây là retry.
7. Lưu match mới vào `media_face_matches`.
8. Cập nhật `tour_media.face_processing_status = COMPLETED`.
9. Publish event kết quả:

```text
MEDIA_FACE_PROCESSED
```

Nếu lỗi:

1. Cập nhật `tour_media.face_processing_status = FAILED`.
2. Lưu `face_processing_error`.
3. Publish event:

```text
MEDIA_FACE_PROCESSED
```

### 3. Retry

Nút **Gọi lại** trên màn duyệt media không nên xử lý trực tiếp trong request. Nút này nên publish lại Kafka message:

```text
MEDIA_UPLOADED
```

Khác biệt:

- `attempt` tăng thêm 1.
- Có thể thêm `retryReason`.
- Worker xóa match cũ trước khi lưu match mới.

Payload retry gợi ý:

```json
{
  "mediaId": "uuid",
  "tourId": "uuid",
  "schoolId": "uuid",
  "documentMetadataId": "uuid",
  "requestedBy": "uuid",
  "requestedAt": "2026-07-12T12:05:00Z",
  "attempt": 2,
  "retryReason": "ADMIN_RETRY"
}
```

### 4. Idempotency

Worker cần xử lý idempotent để tránh Kafka gửi trùng message:

- Dùng `mediaId` làm khóa chính của job.
- Nếu media đã `COMPLETED` và không phải retry thì bỏ qua.
- Nếu là retry thì xóa match cũ rồi xử lý lại.
- Không tạo thêm bảng job mặc định; dùng `tour_media.face_processing_status`,
  `face_processing_error`, Kafka retry metadata, log và metric để tracking.

### 5. Topic / Event Gợi Ý

- `MEDIA_UPLOADED`: yêu cầu worker xử lý ảnh mới.
- `MEDIA_FACE_PROCESSED`: xử lý thành công hoặc thất bại; payload mang status.
- `MEDIA_FACE_MATCH_FOUND`: optional, phát event khi match được học sinh.

## Trường Hợp Upload Cả Nghìn Ảnh

Nếu upload cả nghìn ảnh media cùng lúc, không nên xử lý InsightFace trực tiếp trong request upload. Request upload chỉ nên lưu dữ liệu và đẩy job vào Kafka.

Luồng đề xuất:

```text
Bulk Upload
  -> S3
  -> tour_media: PENDING
  -> Kafka media.events: MEDIA_UPLOADED
  -> Face Worker Pool
  -> InsightFace /recognize
  -> pgvector match
  -> media_face_matches
  -> tour_media: COMPLETED/FAILED
  -> UI progress
```

API upload cần làm nhanh:

1. Upload file lên S3.
2. Tạo record `tour_media`.
3. Set `face_processing_status = PROCESSING`.
4. Publish từng media thành một Kafka message.
5. Trả response cho user, không chờ InsightFace xử lý xong.

Face worker xử lý từ từ:

1. Đọc job từ Kafka.
2. Giới hạn concurrency, ví dụ 2-5 ảnh/worker tùy CPU/GPU.
3. Tải ảnh từ S3.
4. Gọi InsightFace `/recognize`.
5. Match vector trong DB.
6. Lưu `media_face_matches`.
7. Cập nhật trạng thái media.

Cơ chế cần có khi xử lý số lượng lớn:

- **Backpressure**: Kafka giữ hàng đợi, worker xử lý theo tốc độ chịu được.
- **Worker pool**: scale ngang nhiều worker khi cần.
- **Rate limit**: tránh gọi InsightFace quá tải.
- **Retry giới hạn**: retry tối đa 3 lần cho lỗi tạm thời.
- **Dead-letter topic**: đẩy job lỗi nhiều lần vào `MEDIA_FACE_PROCESS_DLQ`.
- **Progress tracking**: admin xem được đã xử lý bao nhiêu ảnh trên tổng số.
- **Idempotency**: cùng một `mediaId` không bị xử lý trùng.
- **Roster filter**: chỉ match với học sinh trong tour đó để nhanh và ít sai hơn.
- **pgvector index**: cần HNSW/IVFFLAT khi bảng `face_embedding` lớn.

Gợi ý bảng tracking:

```text
Use `tour_media.face_processing_status` + logs/metrics by default
```

Các cột nên có:

- `id`
- `media_id`
- `tour_id`
- `status`
- `attempt`
- `last_error`
- `started_at`
- `finished_at`
- `created_at`
- `updated_at`

UI nên hiển thị tiến độ theo tour:

- Tổng số ảnh.
- Số ảnh `PENDING`.
- Số ảnh `PROCESSING`.
- Số ảnh `COMPLETED`.
- Số ảnh `FAILED`.
- Nút retry cho ảnh lỗi hoặc retry toàn bộ ảnh lỗi.

## Tối Ưu Nên Làm

- Thêm index pgvector HNSW cho `face_embedding.embedding`.
- Khi match media, ưu tiên lọc theo roster của tour thay vì toàn trường.
- Mỗi học sinh nên có 3-5 ảnh sample thay vì 1 ảnh.
- Chỉ dùng sample rõ mặt, ít mờ, ánh sáng tốt làm embedding chính.
- Nếu dữ liệu rất lớn, cân nhắc Qdrant, Milvus hoặc Elasticsearch vector search.

Ví dụ index:

```sql
CREATE INDEX IF NOT EXISTS idx_face_embedding_embedding_hnsw
ON face_embedding
USING hnsw (embedding vector_cosine_ops)
WHERE status = 'ACTIVE';
```

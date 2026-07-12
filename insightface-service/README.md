# VentourKids InsightFace Service

Service này dùng để phát hiện khuôn mặt, tạo embedding và đối chiếu học sinh trong ảnh chuyến đi.

InsightFace không lưu ảnh học sinh bên trong service. Ảnh được lưu ở S3, còn vector khuôn mặt dùng để so khớp được lưu trong database.

## Dữ Liệu Liên Quan

- `booking_roster_students`: danh sách học sinh.
- `parent.parent_child_links`: link tài khoản cha/mẹ với học sinh.
- `parent.child_consents`: consent của phụ huynh, ví dụ `FACE_ATTENDANCE`.
- `face_profile`: hồ sơ khuôn mặt của học sinh.
- `face_sample`: ảnh khuôn mặt đã upload, trỏ tới S3.
- `face_embedding`: vector khuôn mặt dùng để so khớp.
- `media_face_match`: kết quả nhận diện học sinh trong media.

## API InsightFace

- `GET /health`: kiểm tra service.
- `POST /embed`: nhận ảnh khuôn mặt, trả embedding.
- `POST /recognize`: nhận ảnh media, detect mặt và tìm học sinh khớp.

Chạy local:

```bash
docker compose --profile face up --build insightface
```

Cấu hình Spring Boot:

```properties
INSIGHTFACE_ENABLED=true
INSIGHTFACE_BASE_URL=http://insightface:8088
```

## Link Cha/Mẹ Với Học Sinh

Link tài khoản cha/mẹ với học sinh không tự đăng ký khuôn mặt.

Endpoint:

```text
POST /api/v1/parents/link-child/{studentId}
```

Luồng xử lý:

1. Parent chọn học sinh từ `booking_roster_students`.
2. API kiểm tra học sinh còn `ACTIVE`.
3. API tạo/cập nhật `parent.parent_child_links`.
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
7. Tạo/cập nhật `face_profile`.
8. Lưu ảnh vào `face_sample`.
9. Nếu có embedding hợp lệ, lưu vector vào `face_embedding` và set `face_profile.status = ACTIVE`.
10. Lưu lịch sử submit vào `parent.face_sample_submissions`.

Nếu ảnh không detect được mặt thì không có embedding để so khớp media. Học sinh chưa được xem là enroll khuôn mặt thành công.

## Nhận Diện Học Sinh Trong Media

Khi upload ảnh chuyến đi:

1. API lưu media lên S3 và tạo `tour_media`.
2. API gọi InsightFace `/recognize`.
3. InsightFace detect tất cả khuôn mặt trong ảnh.
4. Mỗi khuôn mặt được chuyển thành embedding.
5. Service query `face_embedding` bằng pgvector.
6. Chỉ so với `face_profile` và `face_embedding` đang `ACTIVE`.
7. Nếu có `schoolId`, chỉ match trong cùng trường.
8. Nếu confidence đạt ngưỡng, trả về `studentId`.
9. API lưu kết quả vào `media_face_match`.
10. Trang duyệt media hiển thị học sinh được match.

So khớp vector:

```sql
ORDER BY fe.embedding <=> input_embedding
```

## Gọi Lại InsightFace

Nút **Gọi lại** ở trang duyệt media dùng để xử lý lại ảnh:

1. API tải lại ảnh media từ S3.
2. Xóa match cũ trong `media_face_match`.
3. Set trạng thái media về `PROCESSING`.
4. Gọi lại `/recognize`.
5. Lưu kết quả mới.

Dùng khi vừa seed thêm embedding, sửa service, hoặc InsightFace lỗi tạm thời.

## Hướng Scale

Khi tải tăng, nên chuyển face processing sang async:

1. Upload media chỉ lưu S3 và DB.
2. API publish job vào Kafka, ví dụ `MEDIA_FACE_PROCESS_REQUESTED`.
3. Face worker đọc job.
4. Worker tải ảnh từ S3.
5. Worker gọi InsightFace hoặc chạy model.
6. Worker lưu `media_face_match`.
7. Worker cập nhật `face_processing_status`.
8. UI poll/refetch trạng thái.

Lợi ích:

- Upload nhanh hơn.
- Retry dễ hơn.
- Scale ngang nhiều worker.
- Lỗi InsightFace không làm hỏng request upload.

## Luồng Kafka Đề Xuất

Luồng này dùng để tách việc upload media khỏi việc nhận diện khuôn mặt.

### 1. Producer: API Upload Media

Khi người dùng upload ảnh chuyến đi:

1. API upload file lên S3.
2. API tạo record `tour_media`.
3. API set `face_processing_status = PENDING`.
4. API publish message vào Kafka topic:

```text
MEDIA_FACE_PROCESS_REQUESTED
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

Face worker subscribe topic `MEDIA_FACE_PROCESS_REQUESTED`.

Luồng xử lý:

1. Nhận message từ Kafka.
2. Lock hoặc kiểm tra `tour_media.face_processing_status`.
3. Set trạng thái thành `PROCESSING`.
4. Tải ảnh từ S3 bằng `documentMetadataId` hoặc `objectKey`.
5. Gọi InsightFace `/recognize`.
6. Xóa match cũ của media nếu đây là retry.
7. Lưu match mới vào `media_face_match`.
8. Cập nhật `tour_media.face_processing_status = COMPLETED`.
9. Publish event kết quả:

```text
MEDIA_FACE_PROCESS_COMPLETED
```

Nếu lỗi:

1. Cập nhật `tour_media.face_processing_status = FAILED`.
2. Lưu `face_processing_error`.
3. Publish event:

```text
MEDIA_FACE_PROCESS_FAILED
```

### 3. Retry

Nút **Gọi lại** trên màn duyệt media không nên xử lý trực tiếp trong request. Nút này nên publish lại Kafka message:

```text
MEDIA_FACE_PROCESS_REQUESTED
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
- Có thể lưu thêm bảng `media_face_processing_jobs` để tracking attempt, status, error và thời gian xử lý.

### 5. Topic Gợi Ý

- `MEDIA_FACE_PROCESS_REQUESTED`: yêu cầu xử lý nhận diện.
- `MEDIA_FACE_PROCESS_COMPLETED`: xử lý thành công.
- `MEDIA_FACE_PROCESS_FAILED`: xử lý lỗi.
- `MEDIA_FACE_MATCH_FOUND`: optional, phát event khi match được học sinh.

## Trường Hợp Upload Cả Nghìn Ảnh

Nếu upload cả nghìn ảnh media cùng lúc, không nên xử lý InsightFace trực tiếp trong request upload. Request upload chỉ nên lưu dữ liệu và đẩy job vào Kafka.

Luồng đề xuất:

```text
Bulk Upload
  -> S3
  -> tour_media: PENDING
  -> Kafka: MEDIA_FACE_PROCESS_REQUESTED
  -> Face Worker Pool
  -> InsightFace /recognize
  -> pgvector match
  -> media_face_match
  -> tour_media: COMPLETED/FAILED
  -> UI progress
```

API upload cần làm nhanh:

1. Upload file lên S3.
2. Tạo record `tour_media`.
3. Set `face_processing_status = PENDING`.
4. Publish từng media thành một Kafka message.
5. Trả response cho user, không chờ InsightFace xử lý xong.

Face worker xử lý từ từ:

1. Đọc job từ Kafka.
2. Giới hạn concurrency, ví dụ 2-5 ảnh/worker tùy CPU/GPU.
3. Tải ảnh từ S3.
4. Gọi InsightFace `/recognize`.
5. Match vector trong DB.
6. Lưu `media_face_match`.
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
media_face_processing_jobs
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

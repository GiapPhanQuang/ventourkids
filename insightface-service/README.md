# VentourKids InsightFace Service

> Current implementation note: use `booking_roster_students`,
> `face_embedding.roster_student_id`, `tour_media`, `media_face_matches`, and
> the existing `elasticsearch_sync_outbox`. Do not reintroduce the old
> `face_profile`, `face_sample`, `media_asset`, `media_face_detection`, or
> `media_student_match` branch for group-photo recognition.
> Shared face contract: `04-Implement/face-filter/KTBMS-FACE-MEDIA-SHARED-CORE.md`.

Service n├áy d├╣ng ─æß╗â ph├ít hiß╗çn khu├┤n mß║╖t, tß║ío embedding v├á ─æß╗æi chiß║┐u hß╗ìc sinh trong ß║únh chuyß║┐n ─æi.

InsightFace kh├┤ng l╞░u ß║únh hß╗ìc sinh b├¬n trong service. ß║ónh ─æ╞░ß╗úc l╞░u ß╗ƒ S3, c├▓n vector khu├┤n mß║╖t d├╣ng ─æß╗â so khß╗¢p ─æ╞░ß╗úc l╞░u trong database.

## Dß╗» Liß╗çu Li├¬n Quan

- `booking_roster_students`: danh s├ích hß╗ìc sinh.
- `parent_child_links`: link t├ái khoß║ún cha/mß║╣ vß╗¢i hß╗ìc sinh.
- `child_consents`: consent cß╗ºa phß╗Ñ huynh, v├¡ dß╗Ñ `FACE_ATTENDANCE`.
- `face_embedding`: vector khu├┤n mß║╖t, trß╗Å trß╗▒c tiß║┐p tß╗¢i `booking_roster_students.id`.
- `tour_media`: media chuyß║┐n ─æi ─æ├ú upload.
- `media_face_matches`: kß║┐t quß║ú nhß║¡n diß╗çn hß╗ìc sinh trong media.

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

- `GET /health`: kiß╗âm tra service.
- `POST /embed`: nhß║¡n ß║únh khu├┤n mß║╖t, trß║ú embedding.
- `POST /recognize`: nhß║¡n ß║únh media, detect mß║╖t v├á t├¼m hß╗ìc sinh khß╗¢p.

Chß║íy local:

```bash
docker compose --profile face up --build insightface
```

Cß║Ñu h├¼nh Spring Boot:

```properties
INSIGHTFACE_ENABLED=true
INSIGHTFACE_BASE_URL=http://insightface:8088
```

## Link Cha/Mß║╣ Vß╗¢i Hß╗ìc Sinh

Link t├ái khoß║ún cha/mß║╣ vß╗¢i hß╗ìc sinh kh├┤ng tß╗▒ ─æ─âng k├╜ khu├┤n mß║╖t.

Endpoint:

```text
POST /api/v1/parents/link-child/{studentId}
```

Luß╗ông xß╗¡ l├╜:

1. Parent chß╗ìn hß╗ìc sinh tß╗½ `booking_roster_students`.
2. API kiß╗âm tra hß╗ìc sinh c├▓n `ACTIVE`.
3. API tß║ío/cß║¡p nhß║¡t `parent_child_links`.
4. L╞░u th├┤ng tin phß╗Ñ huynh nhß║¡p: ng╞░ß╗¥i gi├ím hß╗Ö, quan hß╗ç, sß╗æ ─æiß╗çn thoß║íi, ghi ch├║.
5. Link c├│ trß║íng th├íi `ACTIVE`.

Sau b╞░ß╗¢c n├áy parent xem ─æ╞░ß╗úc th├┤ng tin con. Muß╗æn nhß║¡n diß╗çn khu├┤n mß║╖t th├¼ phß║úi upload ß║únh ─æ─âng k├╜ ß╗ƒ b╞░ß╗¢c tiß║┐p theo.

## ─É─âng K├╜ ß║ónh Khu├┤n Mß║╖t

Endpoint:

```text
POST /api/v1/parents/children/{studentId}/face/samples/upload
```

Luß╗ông xß╗¡ l├╜:

1. Kiß╗âm tra parent ─æ├ú link `ACTIVE` vß╗¢i hß╗ìc sinh.
2. Kiß╗âm tra/g├ín consent `FACE_ATTENDANCE = GRANTED`.
3. Validate ß║únh: JPEG, PNG, WebP v├á tß╗æi ─æa 10MB.
4. Upload ß║únh l├¬n S3.
5. L╞░u metadata ß║únh v├áo `document_metadata`.
6. Gß╗ìi InsightFace `/embed` ─æß╗â detect mß║╖t v├á tß║ío embedding.
7. L╞░u URL ß║únh ─æß║íi diß╗çn v├áo `booking_roster_students.profile_image_url`.
8. Nß║┐u c├│ embedding hß╗úp lß╗ç, l╞░u vector v├áo `face_embedding.roster_student_id`.
Nß║┐u ß║únh kh├┤ng detect ─æ╞░ß╗úc mß║╖t th├¼ kh├┤ng c├│ embedding ─æß╗â so khß╗¢p media. Hß╗ìc sinh ch╞░a ─æ╞░ß╗úc xem l├á enroll khu├┤n mß║╖t th├ánh c├┤ng.

## Nhß║¡n Diß╗çn Hß╗ìc Sinh Trong Media

Khi upload ß║únh chuyß║┐n ─æi:

1. API l╞░u media l├¬n S3 v├á tß║ío `tour_media`.
2. API publish `MEDIA_UPLOADED` v├áo `media.events` (logical alias
   `media.uploaded`).
3. Server AI Worker nhß║¡n event v├á tß║úi ß║únh tß╗½ S3.
4. Worker gß╗ìi InsightFace `/recognize`.
5. InsightFace detect tß║Ñt cß║ú khu├┤n mß║╖t trong ß║únh.
6. Mß╗ùi khu├┤n mß║╖t ─æ╞░ß╗úc chuyß╗ân th├ánh embedding ─æ├ú normalize.
7. Service query `face_embedding` bß║▒ng pgvector.
8. Chß╗ë so vß╗¢i `booking_roster_students` v├á `face_embedding` ─æang `ACTIVE`.
9. Lu├┤n scope theo `tourId`; nß║┐u c├│ `groupId` th├¼ d├╣ng cß╗Öt nh├│m/lß╗¢p sß║╡n c├│.
10. Nß║┐u confidence ─æß║ít ng╞░ß╗íng, trß║ú vß╗ü `booking_roster_students.id` l├ám `studentId`.
11. Worker l╞░u logical `media_student_match` v├áo `media_face_matches`.
12. Worker publish `MEDIA_FACE_PROCESSED`.
13. Trang duyß╗çt media hiß╗ân thß╗ï hß╗ìc sinh ─æ╞░ß╗úc match.

So khß╗¢p vector:

```sql
ORDER BY fe.embedding <=> input_embedding
```

## Gß╗ìi Lß║íi InsightFace

N├║t **Gß╗ìi lß║íi** ß╗ƒ trang duyß╗çt media d├╣ng ─æß╗â xß╗¡ l├╜ lß║íi ß║únh:

1. API set trß║íng th├íi media vß╗ü `PROCESSING`.
2. API publish lß║íi `MEDIA_UPLOADED` vß╗¢i `attempt` t─âng th├¬m.
3. Server AI Worker tß║úi lß║íi ß║únh media tß╗½ S3.
4. Worker x├│a match c┼⌐ trong `media_face_matches`.
5. Worker gß╗ìi lß║íi `/recognize`.
6. Worker l╞░u kß║┐t quß║ú mß╗¢i v├á publish `MEDIA_FACE_PROCESSED`.

D├╣ng khi vß╗½a seed th├¬m embedding, sß╗¡a service, hoß║╖c InsightFace lß╗ùi tß║ím thß╗¥i.

## H╞░ß╗¢ng Scale

Face processing for media should run async by default:

1. Upload media chß╗ë l╞░u S3 v├á DB.
2. API publish `MEDIA_UPLOADED` v├áo Kafka topic `media.events`.
3. Face worker ─æß╗ìc job.
4. Worker tß║úi ß║únh tß╗½ S3.
5. Worker gß╗ìi InsightFace hoß║╖c chß║íy model.
6. Worker l╞░u `media_face_matches`.
7. Worker cß║¡p nhß║¡t `face_processing_status`.
8. UI poll/refetch trß║íng th├íi.

Lß╗úi ├¡ch:

- Upload nhanh h╞ín.
- Retry dß╗à h╞ín.
- Scale ngang nhiß╗üu worker.
- Lß╗ùi InsightFace kh├┤ng l├ám hß╗Ång request upload.

## Luß╗ông Kafka Chuß║⌐n

Luß╗ông n├áy t├ích viß╗çc upload media khß╗Åi viß╗çc nhß║¡n diß╗çn khu├┤n mß║╖t.

### 1. Producer: API Upload Media

Khi ng╞░ß╗¥i d├╣ng upload ß║únh chuyß║┐n ─æi:

1. API upload file l├¬n S3.
2. API tß║ío record `tour_media`.
3. API set `face_processing_status = PROCESSING`.
4. API publish message v├áo Kafka topic `media.events` vß╗¢i event type:

```text
MEDIA_UPLOADED
```

Payload gß╗úi ├╜:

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

Face worker subscribe topic `media.events` v├á chß╗ë xß╗¡ l├╜ event type
`MEDIA_UPLOADED` cho media type `IMAGE`.

Luß╗ông xß╗¡ l├╜:

1. Nhß║¡n message tß╗½ Kafka.
2. Lock hoß║╖c kiß╗âm tra `tour_media.face_processing_status`.
3. Set trß║íng th├íi th├ánh `PROCESSING`.
4. Tß║úi ß║únh tß╗½ S3 bß║▒ng `documentMetadataId` hoß║╖c `objectKey`.
5. Gß╗ìi InsightFace `/recognize`.
6. X├│a match c┼⌐ cß╗ºa media nß║┐u ─æ├óy l├á retry.
7. L╞░u match mß╗¢i v├áo `media_face_matches`.
8. Cß║¡p nhß║¡t `tour_media.face_processing_status = COMPLETED`.
9. Publish event kß║┐t quß║ú:

```text
MEDIA_FACE_PROCESSED
```

Nß║┐u lß╗ùi:

1. Cß║¡p nhß║¡t `tour_media.face_processing_status = FAILED`.
2. L╞░u `face_processing_error`.
3. Publish event:

```text
MEDIA_FACE_PROCESSED
```

### 3. Retry

N├║t **Gß╗ìi lß║íi** tr├¬n m├án duyß╗çt media kh├┤ng n├¬n xß╗¡ l├╜ trß╗▒c tiß║┐p trong request. N├║t n├áy n├¬n publish lß║íi Kafka message:

```text
MEDIA_UPLOADED
```

Kh├íc biß╗çt:

- `attempt` t─âng th├¬m 1.
- C├│ thß╗â th├¬m `retryReason`.
- Worker x├│a match c┼⌐ tr╞░ß╗¢c khi l╞░u match mß╗¢i.

Payload retry gß╗úi ├╜:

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

Worker cß║ºn xß╗¡ l├╜ idempotent ─æß╗â tr├ính Kafka gß╗¡i tr├╣ng message:

- D├╣ng `mediaId` l├ám kh├│a ch├¡nh cß╗ºa job.
- Nß║┐u media ─æ├ú `COMPLETED` v├á kh├┤ng phß║úi retry th├¼ bß╗Å qua.
- Nß║┐u l├á retry th├¼ x├│a match c┼⌐ rß╗ôi xß╗¡ l├╜ lß║íi.
- Kh├┤ng tß║ío th├¬m bß║úng job mß║╖c ─æß╗ïnh; d├╣ng `tour_media.face_processing_status`,
  `face_processing_error`, Kafka retry metadata, log v├á metric ─æß╗â tracking.

### 5. Topic / Event Gß╗úi ├¥

- `MEDIA_UPLOADED`: y├¬u cß║ºu worker xß╗¡ l├╜ ß║únh mß╗¢i.
- `MEDIA_FACE_PROCESSED`: xß╗¡ l├╜ th├ánh c├┤ng hoß║╖c thß║Ñt bß║íi; payload mang status.
- `MEDIA_FACE_MATCH_FOUND`: optional, ph├ít event khi match ─æ╞░ß╗úc hß╗ìc sinh.

## Tr╞░ß╗¥ng Hß╗úp Upload Cß║ú Ngh├¼n ß║ónh

Nß║┐u upload cß║ú ngh├¼n ß║únh media c├╣ng l├║c, kh├┤ng n├¬n xß╗¡ l├╜ InsightFace trß╗▒c tiß║┐p trong request upload. Request upload chß╗ë n├¬n l╞░u dß╗» liß╗çu v├á ─æß║⌐y job v├áo Kafka.

Luß╗ông ─æß╗ü xuß║Ñt:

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

API upload cß║ºn l├ám nhanh:

1. Upload file l├¬n S3.
2. Tß║ío record `tour_media`.
3. Set `face_processing_status = PROCESSING`.
4. Publish tß╗½ng media th├ánh mß╗Öt Kafka message.
5. Trß║ú response cho user, kh├┤ng chß╗¥ InsightFace xß╗¡ l├╜ xong.

Face worker xß╗¡ l├╜ tß╗½ tß╗½:

1. ─Éß╗ìc job tß╗½ Kafka.
2. Giß╗¢i hß║ín concurrency, v├¡ dß╗Ñ 2-5 ß║únh/worker t├╣y CPU/GPU.
3. Tß║úi ß║únh tß╗½ S3.
4. Gß╗ìi InsightFace `/recognize`.
5. Match vector trong DB.
6. L╞░u `media_face_matches`.
7. Cß║¡p nhß║¡t trß║íng th├íi media.

C╞í chß║┐ cß║ºn c├│ khi xß╗¡ l├╜ sß╗æ l╞░ß╗úng lß╗¢n:

- **Backpressure**: Kafka giß╗» h├áng ─æß╗úi, worker xß╗¡ l├╜ theo tß╗æc ─æß╗Ö chß╗ïu ─æ╞░ß╗úc.
- **Worker pool**: scale ngang nhiß╗üu worker khi cß║ºn.
- **Rate limit**: tr├ính gß╗ìi InsightFace qu├í tß║úi.
- **Retry giß╗¢i hß║ín**: retry tß╗æi ─æa 3 lß║ºn cho lß╗ùi tß║ím thß╗¥i.
- **Dead-letter topic**: ─æß║⌐y job lß╗ùi nhiß╗üu lß║ºn v├áo `MEDIA_FACE_PROCESS_DLQ`.
- **Progress tracking**: admin xem ─æ╞░ß╗úc ─æ├ú xß╗¡ l├╜ bao nhi├¬u ß║únh tr├¬n tß╗òng sß╗æ.
- **Idempotency**: c├╣ng mß╗Öt `mediaId` kh├┤ng bß╗ï xß╗¡ l├╜ tr├╣ng.
- **Roster filter**: chß╗ë match vß╗¢i hß╗ìc sinh trong tour ─æ├│ ─æß╗â nhanh v├á ├¡t sai h╞ín.
- **pgvector index**: cß║ºn HNSW/IVFFLAT khi bß║úng `face_embedding` lß╗¢n.

Gß╗úi ├╜ bß║úng tracking:

```text
Use `tour_media.face_processing_status` + logs/metrics by default
```

C├íc cß╗Öt n├¬n c├│:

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

UI n├¬n hiß╗ân thß╗ï tiß║┐n ─æß╗Ö theo tour:

- Tß╗òng sß╗æ ß║únh.
- Sß╗æ ß║únh `PENDING`.
- Sß╗æ ß║únh `PROCESSING`.
- Sß╗æ ß║únh `COMPLETED`.
- Sß╗æ ß║únh `FAILED`.
- N├║t retry cho ß║únh lß╗ùi hoß║╖c retry to├án bß╗Ö ß║únh lß╗ùi.

## Tß╗æi ╞»u N├¬n L├ám

- Th├¬m index pgvector HNSW cho `face_embedding.embedding`.
- Khi match media, ╞░u ti├¬n lß╗ìc theo roster cß╗ºa tour thay v├¼ to├án tr╞░ß╗¥ng.
- Mß╗ùi hß╗ìc sinh n├¬n c├│ 3-5 ß║únh sample thay v├¼ 1 ß║únh.
- Chß╗ë d├╣ng sample r├╡ mß║╖t, ├¡t mß╗¥, ├ính s├íng tß╗æt l├ám embedding ch├¡nh.
- Nß║┐u dß╗» liß╗çu rß║Ñt lß╗¢n, c├ón nhß║»c Qdrant, Milvus hoß║╖c Elasticsearch vector search.

V├¡ dß╗Ñ index:

```sql
CREATE INDEX IF NOT EXISTS idx_face_embedding_embedding_hnsw
ON face_embedding
USING hnsw (embedding vector_cosine_ops)
WHERE status = 'ACTIVE';
```

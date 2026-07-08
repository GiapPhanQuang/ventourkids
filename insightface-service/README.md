# VentourKids InsightFace Service

Local HTTP service for face detection and embedding extraction. The Spring Boot API posts tour media images to `/recognize`; this service detects faces with InsightFace and, when pgvector data is available, matches embeddings against `face_vector.face_embedding`.

## Docker

```bash
docker compose --profile face up --build insightface
```

To enable Spring Boot calls:

```properties
INSIGHTFACE_ENABLED=true
INSIGHTFACE_BASE_URL=http://insightface:8088
```

The first start downloads the InsightFace model pack into the `ventourkid_insightface_models` Docker volume.

## Endpoints

- `GET /health`
- `POST /recognize` multipart fields: `tourId`, optional `schoolId`, `image`
- `POST /embed` multipart field: `image`

If the database is unavailable or no enrolled embeddings exist, `/recognize` still returns detected faces with `studentId=null`.

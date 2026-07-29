import hashlib
import json
import logging
import os
from functools import lru_cache
from typing import Any
from urllib.parse import quote, urlsplit, urlunsplit
from uuid import UUID

import cv2
import io
import numpy as np
from PIL import Image, ImageOps
import psycopg
from fastapi import Depends, FastAPI, File, Form, Header, HTTPException, UploadFile, status
from insightface.app import FaceAnalysis
from pydantic import BaseModel

logger = logging.getLogger("ventourkids.insightface")
logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"))


class Settings(BaseModel):
    api_key: str = os.getenv("INSIGHTFACE_API_KEY", "")
    model_name: str = os.getenv("INSIGHTFACE_MODEL_NAME", "buffalo_l")
    providers: list[str] = [
        provider.strip()
        for provider in os.getenv("INSIGHTFACE_PROVIDERS", "CPUExecutionProvider").split(",")
        if provider.strip()
    ]
    det_size: tuple[int, int] = (
        int(os.getenv("INSIGHTFACE_DET_WIDTH", "640")),
        int(os.getenv("INSIGHTFACE_DET_HEIGHT", "640")),
    )
    match_threshold: float = float(os.getenv("INSIGHTFACE_MATCH_THRESHOLD", "0.55"))
    candidate_threshold: float = float(os.getenv("INSIGHTFACE_CANDIDATE_THRESHOLD", "0.45"))
    top_k: int = int(os.getenv("INSIGHTFACE_TOP_K", "1"))
    db_enabled: bool = os.getenv("INSIGHTFACE_DB_SEARCH_ENABLED", "true").lower() == "true"
    postgres_url: str = os.getenv("POSTGRES_URL", "")
    postgres_user: str = os.getenv("POSTGRES_USER", "")
    postgres_password: str = os.getenv("POSTGRES_PASSWORD", "")


class FaceEmbedding(BaseModel):
    boundingBox: str
    providerFaceId: str
    embedding: list[float]


class FaceMatch(BaseModel):
    studentId: UUID | None
    studentDisplayName: str | None = None
    confidence: float
    boundingBox: str
    providerFaceId: str


class FaceResponse(BaseModel):
    faces: list[FaceMatch]


class SchemaCapabilities(BaseModel):
    face_embedding_roster_student_id: bool
    face_embedding_is_primary: bool
    roster_operation_plan_id: bool
    roster_booking_id: bool
    roster_class_id: bool
    operation_plan_students: bool


app = FastAPI(title="VentourKids InsightFace Service", version="1.0.0")


@lru_cache
def settings() -> Settings:
    return Settings()


@lru_cache
def face_app() -> FaceAnalysis:
    cfg = settings()
    logger.info("Loading InsightFace model=%s providers=%s", cfg.model_name, cfg.providers)
    model = FaceAnalysis(name=cfg.model_name, providers=cfg.providers)
    ctx_id = 0 if any(provider.startswith("CUDA") for provider in cfg.providers) else -1
    model.prepare(ctx_id=ctx_id, det_size=cfg.det_size)
    return model


def require_api_key(
    authorization: str | None = Header(default=None),
    cfg: Settings = Depends(settings),
) -> None:
    if not cfg.api_key:
        return
    expected = f"Bearer {cfg.api_key}"
    if authorization != expected:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid InsightFace API key")


@app.get("/health")
def health(cfg: Settings = Depends(settings)) -> dict[str, Any]:
    return {
        "status": "ok",
        "model": cfg.model_name,
        "providers": cfg.providers,
        "dbSearchEnabled": cfg.db_enabled,
    }


@app.post("/embed", dependencies=[Depends(require_api_key)])
async def embed(image: UploadFile = File(...)) -> dict[str, list[FaceEmbedding]]:
    img = await read_image(image)
    return {"faces": extract_embeddings(img)}


@app.post("/recognize", response_model=FaceResponse, dependencies=[Depends(require_api_key)])
async def recognize(
    tourId: UUID = Form(...),
    image: UploadFile = File(...),
    groupId: UUID | None = Form(default=None),
    schoolId: UUID | None = Form(default=None),
    cfg: Settings = Depends(settings),
) -> FaceResponse:
    img = await read_image(image)
    embeddings = extract_embeddings(img)
    resolved_school_id = schoolId
    faces: list[FaceMatch] = []

    for detected in embeddings:
        match = find_best_match(
            detected.embedding,
            tourId,
            groupId,
            resolved_school_id,
            cfg,
        )
        faces.append(
            FaceMatch(
                studentId=match.get("student_id") if match else None,
                studentDisplayName=match.get("student_display_name") if match else None,
                confidence=float(match["confidence"]) if match else 0.0,
                boundingBox=detected.boundingBox,
                providerFaceId=detected.providerFaceId,
            )
        )

    logger.info(
        "Recognized %s faces with %s nearest candidates for tourId=%s groupId=%s schoolId=%s threshold=%s candidateThreshold=%s",
        len(faces),
        sum(1 for face in faces if face.studentId is not None),
        tourId,
        groupId,
        resolved_school_id,
        cfg.match_threshold,
        cfg.candidate_threshold,
    )
    return FaceResponse(faces=faces)


async def read_image(image: UploadFile) -> np.ndarray:
    content = await image.read()
    if not content:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Image is required")

    try:
        pil_image = Image.open(io.BytesIO(content))
        pil_image = ImageOps.exif_transpose(pil_image)
        if pil_image.mode != "RGB":
            pil_image = pil_image.convert("RGB")
        rgb = np.asarray(pil_image)
        img = cv2.cvtColor(rgb, cv2.COLOR_RGB2BGR)
    except Exception:
        data = np.frombuffer(content, dtype=np.uint8)
        img = cv2.imdecode(data, cv2.IMREAD_COLOR)

    if img is None:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Unsupported or corrupt image")
    return img


def extract_embeddings(img: np.ndarray) -> list[FaceEmbedding]:
    faces = face_app().get(img)
    results: list[FaceEmbedding] = []

    for index, face in enumerate(faces):
        embedding = np.asarray(face.embedding, dtype=np.float32)
        norm = np.linalg.norm(embedding)
        if norm > 0:
            embedding = embedding / norm

        bbox = [round(float(value), 2) for value in face.bbox.tolist()]
        provider_face_id = provider_id(index, bbox, embedding)
        results.append(
            FaceEmbedding(
                boundingBox=json.dumps({"x1": bbox[0], "y1": bbox[1], "x2": bbox[2], "y2": bbox[3]}),
                providerFaceId=provider_face_id,
                embedding=embedding.astype(float).tolist(),
            )
        )

    return results


def provider_id(index: int, bbox: list[float], embedding: np.ndarray) -> str:
    digest = hashlib.sha256()
    digest.update(str(index).encode("utf-8"))
    digest.update(json.dumps(bbox, separators=(",", ":")).encode("utf-8"))
    digest.update(embedding[:16].tobytes())
    return f"insightface:{digest.hexdigest()[:32]}"


def find_best_match(
    embedding: list[float],
    tour_id: UUID,
    group_id: UUID | None,
    school_id: UUID | None,
    cfg: Settings,
) -> dict[str, Any] | None:
    if not cfg.db_enabled:
        return None

    dsn = postgres_dsn(cfg)
    if not dsn:
        return None
    try:
        capabilities = schema_capabilities(dsn)
    except Exception as exc:
        logger.warning("Face vector schema lookup skipped: %s", exc)
        return None
    if not capabilities.face_embedding_roster_student_id:
        logger.warning("Face vector search skipped: face_embedding.roster_student_id is missing")
        return None

    vector = "[" + ",".join(f"{value:.10f}" for value in embedding) + "]"
    filters = [
        "brs.roster_status = 'ACTIVE'",
        "fe.status = 'ACTIVE'",
    ]
    if capabilities.face_embedding_is_primary:
        filters.append("fe.is_primary = true")
    params: list[Any] = [vector, vector]

    if capabilities.roster_operation_plan_id:
        filters.append("brs.operation_plan_id = %s")
        params.append(str(tour_id))
    elif capabilities.roster_booking_id:
        filters.append("brs.booking_id = %s")
        params.append(str(tour_id))

    if school_id:
        filters.append("brs.school_id = %s")
        params.append(str(school_id))

    group_filters: list[str] = []
    group_params: list[Any] = []
    if group_id:
        if capabilities.roster_class_id:
            group_filters.append("brs.class_id = %s")
            group_params.append(str(group_id))
        if capabilities.operation_plan_students:
            group_filters.append(
                """
                EXISTS (
                    SELECT 1
                    FROM public.operation_plan_students ops
                    WHERE ops.roster_student_id = brs.id
                      AND ops.group_id = %s
                )
                """
            )
            group_params.append(str(group_id))
        if group_filters:
            filters.append("(" + " OR ".join(group_filters) + ")")
            params.extend(group_params)

    params.extend([vector, max(1, cfg.top_k)])
    where_clause = "\n          AND ".join(filters)

    sql = f"""
        SELECT
            brs.id AS student_id,
            COALESCE(brs.full_name_masked, 'Student ' || brs.row_number) AS student_display_name,
            (1 - (fe.embedding OPERATOR(extensions.<=>) %s::extensions.vector))::float AS confidence,
            (fe.embedding OPERATOR(extensions.<=>) %s::extensions.vector)::float AS distance
        FROM public.face_embedding fe
        JOIN public.booking_roster_students brs ON brs.id = fe.roster_student_id
        WHERE {where_clause}
        ORDER BY fe.embedding OPERATOR(extensions.<=>) %s::extensions.vector
        LIMIT %s
    """

    try:
        with psycopg.connect(dsn, connect_timeout=3) as conn:
            with conn.cursor() as cur:
                cur.execute(sql, params)
                row = cur.fetchone()
                if not row:
                    logger.info(
                        "No enrolled face vectors found for tourId=%s groupId=%s schoolId=%s",
                        tour_id,
                        group_id,
                        school_id,
                    )
                    return None
                confidence = clamp_confidence(float(row[2]))
                if confidence < cfg.candidate_threshold:
                    logger.info(
                        "Nearest face below candidate threshold for tourId=%s: confidence=%.3f threshold=%.3f distance=%.3f",
                        tour_id,
                        confidence,
                        cfg.candidate_threshold,
                        float(row[3]),
                    )
                    return None
                if confidence < cfg.match_threshold:
                    logger.info(
                        "Matched student below match threshold for tourId=%s: studentId=%s confidence=%.3f threshold=%.3f",
                        tour_id,
                        row[0],
                        confidence,
                        cfg.match_threshold,
                    )
                return {
                    "student_id": row[0],
                    "student_display_name": row[1],
                    "confidence": confidence,
                    "distance": float(row[3]),
                }
    except Exception as exc:
        logger.warning("Face vector search skipped: %s", exc)
        return None


@lru_cache(maxsize=8)
def schema_capabilities(dsn: str) -> SchemaCapabilities:
    with psycopg.connect(dsn, connect_timeout=3) as conn:
        with conn.cursor() as cur:
            return SchemaCapabilities(
                face_embedding_roster_student_id=column_exists(cur, "face_embedding", "roster_student_id"),
                face_embedding_is_primary=column_exists(cur, "face_embedding", "is_primary"),
                roster_operation_plan_id=column_exists(cur, "booking_roster_students", "operation_plan_id"),
                roster_booking_id=column_exists(cur, "booking_roster_students", "booking_id"),
                roster_class_id=column_exists(cur, "booking_roster_students", "class_id"),
                operation_plan_students=table_exists(cur, "operation_plan_students"),
            )


def column_exists(cur: psycopg.Cursor[Any], table_name: str, column_name: str) -> bool:
    cur.execute(
        """
        SELECT EXISTS (
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = 'public'
              AND table_name = %s
              AND column_name = %s
        )
        """,
        (table_name, column_name),
    )
    row = cur.fetchone()
    return bool(row and row[0])


def table_exists(cur: psycopg.Cursor[Any], table_name: str) -> bool:
    cur.execute("SELECT to_regclass(%s)", (f"public.{table_name}",))
    row = cur.fetchone()
    return bool(row and row[0])


def postgres_dsn(cfg: Settings) -> str:
    if not cfg.postgres_url:
        return ""

    raw = cfg.postgres_url
    if raw.startswith("jdbc:postgresql://"):
        raw = "postgresql://" + raw[len("jdbc:postgresql://") :]

    parsed = urlsplit(raw)
    if not parsed.scheme.startswith("postgresql"):
        return raw

    if parsed.username:
        return raw

    if not cfg.postgres_user:
        return raw

    auth = quote(cfg.postgres_user)
    if cfg.postgres_password:
        auth += f":{quote(cfg.postgres_password)}"
    netloc = f"{auth}@{parsed.netloc}"
    return urlunsplit((parsed.scheme, netloc, parsed.path, parsed.query, parsed.fragment))


def clamp_confidence(confidence: float) -> float:
    return max(0.0, min(1.0, confidence))

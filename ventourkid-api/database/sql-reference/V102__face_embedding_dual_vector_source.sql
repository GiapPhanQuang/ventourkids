-- KTBMS-FACE-IMP-007: tách 2 embedding/hoc sinh theo nguon model (mobile ONNX vs server InsightFace).
-- Apply manually to every deployed database (Hibernate ddl-auto is disabled).
--
-- Cot model_name/model_version da co ten san trong FaceVectorService (FaceEmbeddingSource) nhung
-- chua tung len schema that (bi hasColumn() guard). Migration nay them that + backfill du lieu cu
-- (moi hang hien co deu do InsightFace server tao ra, vi enrollMultiAngle la duong enroll duy nhat
-- dang dung tren mobile hien tai) roi ghi don embedding_source.

ALTER TABLE face_embedding
    ADD COLUMN IF NOT EXISTS model_name varchar(64);

ALTER TABLE face_embedding
    ADD COLUMN IF NOT EXISTS model_version varchar(64);

ALTER TABLE face_embedding
    ADD COLUMN IF NOT EXISTS embedding_source varchar(32);

-- Backfill du lieu da co: toan bo embedding hien tai deu tu InsightFace server (multi-angle/single
-- image enrollment qua backend), chua co vector mobile ONNX nao duoc luu tu truoc gio.
UPDATE face_embedding
SET model_name = 'InsightFace',
    model_version = 'buffalo_l',
    embedding_source = 'SERVER_INSIGHTFACE'
WHERE embedding_source IS NULL;

ALTER TABLE face_embedding
    ALTER COLUMN embedding_source SET NOT NULL;

ALTER TABLE face_embedding
    DROP CONSTRAINT IF EXISTS ck_face_embedding_source;

ALTER TABLE face_embedding
    ADD CONSTRAINT ck_face_embedding_source
    CHECK (embedding_source IN ('MOBILE_ONNX', 'SERVER_INSIGHTFACE'));

-- Moi hoc sinh chi co toi da 1 vector ACTIVE+primary MOI nguon (thay vi 1 vector duy nhat truoc day,
-- rang buoc do truoc nay chi duoc dam bao bang code trong insertEmbedding(), khong co index).
CREATE UNIQUE INDEX IF NOT EXISTS ux_face_embedding_primary_active_per_source
    ON face_embedding (roster_student_id, embedding_source)
    WHERE is_primary = true AND status = 'ACTIVE';

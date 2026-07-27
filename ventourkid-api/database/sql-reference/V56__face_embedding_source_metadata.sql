-- =============================================================================
-- V56: Face embedding source image metadata
--
-- Run manually in Supabase SQL Editor. The application does not auto-run this.
--
-- Goal:
--   Treat the original face image/sample as the source of truth and the
--   embedding as derived data. Every new embedding can carry image_id and/or
--   face_sample_id plus model/source metadata for audit, regeneration, review,
--   deletion, and future model upgrades.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Source image/capture table for enrollment uploads.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS face_enrollment_capture (
  id                   uuid PRIMARY KEY,
  enrollment_batch_id  uuid NULL,
  roster_student_id    uuid NOT NULL REFERENCES booking_roster_students(id) ON DELETE CASCADE,
  document_metadata_id uuid NULL REFERENCES document_metadata(id) ON DELETE SET NULL,
  image_url            text NOT NULL,
  storage_provider     varchar(50) NOT NULL,
  pose                 varchar(30) NULL,
  detected_face_count  int NOT NULL DEFAULT 0,
  provider_face_id     varchar(255) NULL,
  bounding_box         text NULL,
  accepted             boolean NOT NULL DEFAULT true,
  captured_by          uuid NULL REFERENCES accounts(id) ON DELETE SET NULL,
  captured_at          timestamptz NOT NULL DEFAULT now(),
  created_at           timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_face_enrollment_capture_roster
  ON face_enrollment_capture (roster_student_id, accepted, captured_at DESC);

CREATE INDEX IF NOT EXISTS idx_face_enrollment_capture_document
  ON face_enrollment_capture (document_metadata_id)
  WHERE document_metadata_id IS NOT NULL;

-- Parent single-image submissions already use this table from code paths. Keep it
-- intentionally light because student_id may be a roster id in legacy flows.
CREATE TABLE IF NOT EXISTS face_sample_submissions (
  id             uuid PRIMARY KEY,
  parent_user_id uuid NULL REFERENCES accounts(id) ON DELETE SET NULL,
  student_id     uuid NOT NULL,
  image_url      text NOT NULL,
  captured_at    timestamptz NULL,
  status         varchar(30) NOT NULL,
  created_at     timestamptz NOT NULL DEFAULT now(),
  updated_at     timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_face_sample_submissions_student
  ON face_sample_submissions (student_id, status, created_at DESC);

-- -----------------------------------------------------------------------------
-- 2. Store source ids and metadata directly with each derived embedding.
-- -----------------------------------------------------------------------------
ALTER TABLE face_embedding
  ADD COLUMN IF NOT EXISTS image_id            uuid NULL,
  ADD COLUMN IF NOT EXISTS face_sample_id      uuid NULL,
  ADD COLUMN IF NOT EXISTS model_id            uuid NULL,
  ADD COLUMN IF NOT EXISTS model_name          varchar(100) NOT NULL DEFAULT 'InsightFace',
  ADD COLUMN IF NOT EXISTS model_version       varchar(50) NOT NULL DEFAULT 'buffalo_l',
  ADD COLUMN IF NOT EXISTS embedding_dimension int NOT NULL DEFAULT 512,
  ADD COLUMN IF NOT EXISTS source_type         varchar(40) NULL,
  ADD COLUMN IF NOT EXISTS metadata            jsonb NOT NULL DEFAULT '{}'::jsonb;

COMMENT ON COLUMN face_embedding.image_id IS
  'Source image document_metadata.id used to derive this embedding.';

COMMENT ON COLUMN face_embedding.face_sample_id IS
  'Source face sample/capture id used to derive this embedding; source_type/metadata disambiguates the table.';

COMMENT ON COLUMN face_embedding.metadata IS
  'Trace metadata for derived face embeddings: source ids, model, capture batch, original URL, and regeneration context.';

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1
    FROM pg_constraint
    WHERE conname = 'fk_face_embedding_image_document'
  ) THEN
    ALTER TABLE face_embedding
      ADD CONSTRAINT fk_face_embedding_image_document
      FOREIGN KEY (image_id) REFERENCES document_metadata(id) ON DELETE SET NULL;
  END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_face_embedding_image
  ON face_embedding (image_id)
  WHERE image_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_face_embedding_face_sample
  ON face_embedding (face_sample_id)
  WHERE face_sample_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_face_embedding_source_model
  ON face_embedding (source_type, model_name, model_version, status);

CREATE INDEX IF NOT EXISTS idx_face_embedding_metadata_gin
  ON face_embedding USING gin (metadata);

-- -----------------------------------------------------------------------------
-- 3. Best-effort backfill for legacy embeddings from roster profile image ids.
-- -----------------------------------------------------------------------------
UPDATE face_embedding fe
SET image_id = brs.profile_image_document_metadata_id
FROM booking_roster_students brs
WHERE brs.id = fe.roster_student_id
  AND fe.image_id IS NULL
  AND brs.profile_image_document_metadata_id IS NOT NULL;

UPDATE face_embedding
SET source_type = COALESCE(source_type, 'LEGACY_PROFILE_IMAGE'),
    metadata = metadata || jsonb_strip_nulls(jsonb_build_object(
      'sourceType', COALESCE(source_type, 'LEGACY_PROFILE_IMAGE'),
      'imageId', image_id,
      'modelName', model_name,
      'modelVersion', model_version,
      'embeddingDimension', embedding_dimension
    ))
WHERE metadata = '{}'::jsonb
   OR metadata IS NULL;

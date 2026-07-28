-- V58: Store incident evidences in incident_reports.evidences (jsonb).
-- Removes the separate incident_evidences table if it was created earlier.

ALTER TABLE incident_reports
    ADD COLUMN IF NOT EXISTS evidences jsonb NOT NULL DEFAULT '[]'::jsonb;

-- Migrate rows from legacy table when present (safe no-op if table missing).
DO $$
BEGIN
    IF to_regclass('public.incident_evidences') IS NOT NULL THEN
        UPDATE incident_reports ir
        SET evidences = COALESCE((
            SELECT jsonb_agg(
                jsonb_build_object(
                    'id', ie.id,
                    'evidenceType', ie.evidence_type,
                    'fileUrl', ie.file_url,
                    'noteContent', ie.note_content,
                    'description', ie.description,
                    'uploadedBy', ie.uploaded_by,
                    'uploadedAt', to_jsonb(ie.uploaded_at)
                )
                ORDER BY ie.uploaded_at ASC
            )
            FROM incident_evidences ie
            WHERE ie.incident_id = ir.id
        ), '[]'::jsonb)
        WHERE EXISTS (
            SELECT 1 FROM incident_evidences ie WHERE ie.incident_id = ir.id
        );

        DROP TABLE incident_evidences;
    END IF;
END $$;

COMMENT ON COLUMN incident_reports.evidences IS
    'Append-only evidence list for UC-INC-02 (BR-59). Stored as jsonb array on the report.';

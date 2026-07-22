-- Blog media catalog in system_policies (MEDIA_LIBRARY) instead of blog_media_assets.
-- Safe to re-run (IF NOT EXISTS / ON CONFLICT).

-- Seed empty library when the policy row does not exist yet.
INSERT INTO system_policies (
    id, category, code, name, description, value_text, value_jsonb, created_at, updated_at
)
VALUES (
    '40000000-0000-4000-8000-000000000002',
    'BLOG',
    'MEDIA_LIBRARY',
    'Blog Media Library',
    'Blog media asset catalog (JSON array)',
    'json',
    '[]'::jsonb,
    NOW(),
    NOW()
)
ON CONFLICT (code) DO NOTHING;

-- Migrate legacy blog_media_assets → MEDIA_LIBRARY when the old table still exists
-- and the policy catalog is still empty.
DO $$
DECLARE
    legacy_count bigint;
    policy_json jsonb;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'blog_media_assets'
    ) THEN
        RETURN;
    END IF;

    SELECT value_jsonb INTO policy_json
    FROM system_policies
    WHERE code = 'MEDIA_LIBRARY';

    IF policy_json IS NOT NULL AND jsonb_array_length(policy_json) > 0 THEN
        RETURN;
    END IF;

    SELECT COUNT(*) INTO legacy_count FROM blog_media_assets;
    IF legacy_count = 0 THEN
        RETURN;
    END IF;

    UPDATE system_policies
    SET
        category = 'BLOG',
        name = 'Blog Media Library',
        description = COALESCE(description, 'Migrated from blog_media_assets'),
        value_text = 'json',
        value_jsonb = (
            SELECT COALESCE(jsonb_agg(
                jsonb_build_object(
                    'id', b.id,
                    'document_metadata_id', b.document_metadata_id,
                    'uploaded_by', b.uploaded_by,
                    'media_type', b.media_type,
                    'usage', b.usage,
                    'created_at', b.created_at
                )
                ORDER BY b.created_at
            ), '[]'::jsonb)
            FROM blog_media_assets b
        ),
        updated_at = NOW()
    WHERE code = 'MEDIA_LIBRARY';
END $$;

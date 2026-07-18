CREATE TABLE IF NOT EXISTS blog_media_assets (
    id UUID PRIMARY KEY,
    document_metadata_id UUID NOT NULL UNIQUE REFERENCES document_metadata(id),
    uploaded_by UUID NOT NULL REFERENCES accounts(id),
    media_type VARCHAR(20) NOT NULL CHECK (media_type IN ('IMAGE', 'VIDEO')),
    usage VARCHAR(20) NOT NULL CHECK (usage IN ('COVER', 'CONTENT')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_blog_media_assets_uploaded_by ON blog_media_assets(uploaded_by);
CREATE INDEX IF NOT EXISTS idx_blog_media_assets_created_at ON blog_media_assets(created_at DESC);

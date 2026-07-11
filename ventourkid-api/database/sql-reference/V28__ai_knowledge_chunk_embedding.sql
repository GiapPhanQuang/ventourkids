-- pgvector embeddings for knowledge chunks (Phase 2 / 3b).
-- Requires PostgreSQL with pgvector (Supabase: enabled by default).

CREATE EXTENSION IF NOT EXISTS vector;

ALTER TABLE ai_knowledge_chunk
    ADD COLUMN IF NOT EXISTS embedding vector(1536);

ALTER TABLE ai_knowledge_chunk
    ADD COLUMN IF NOT EXISTS embedding_model VARCHAR(64);

ALTER TABLE ai_knowledge_chunk
    ADD COLUMN IF NOT EXISTS embedding_content_hash VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_ai_knowledge_chunk_embedding_hnsw
    ON ai_knowledge_chunk
    USING hnsw (embedding vector_cosine_ops)
    WHERE embedding IS NOT NULL;

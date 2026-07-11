CREATE TABLE IF NOT EXISTS ai_knowledge_chunk (
    id           UUID PRIMARY KEY,
    chunk_key    VARCHAR(64) NOT NULL,
    section      VARCHAR(120) NOT NULL,
    audience     TEXT NOT NULL,
    question     TEXT NOT NULL,
    answer       TEXT NOT NULL,
    enabled      BOOLEAN NOT NULL DEFAULT TRUE,
    placeholder  BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order   INTEGER NOT NULL DEFAULT 0,
    source_type  VARCHAR(32) NOT NULL DEFAULT 'ADMIN',
    source_ref   VARCHAR(64),
    updated_by   UUID,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_ai_knowledge_chunk_key UNIQUE (chunk_key)
);

CREATE INDEX IF NOT EXISTS idx_ai_knowledge_chunk_enabled_sort
    ON ai_knowledge_chunk (enabled, sort_order, section);

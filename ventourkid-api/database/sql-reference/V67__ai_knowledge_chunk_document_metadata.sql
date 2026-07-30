ALTER TABLE IF EXISTS public.ai_knowledge_chunk
    ADD COLUMN IF NOT EXISTS document_metadata_id uuid;

DO $$
BEGIN
    IF to_regclass('public.ai_knowledge_chunk') IS NOT NULL
       AND to_regclass('public.document_metadata') IS NOT NULL
       AND NOT EXISTS (
        SELECT 1
        FROM pg_constraint con
        JOIN pg_class rel ON rel.oid = con.conrelid
        JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
        WHERE nsp.nspname = 'public'
          AND rel.relname = 'ai_knowledge_chunk'
          AND con.conname = 'fk_ai_knowledge_chunk_document_metadata'
    ) THEN
        ALTER TABLE public.ai_knowledge_chunk
        ADD CONSTRAINT fk_ai_knowledge_chunk_document_metadata
        FOREIGN KEY (document_metadata_id) REFERENCES public.document_metadata(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_ai_knowledge_chunk_document_metadata
    ON public.ai_knowledge_chunk(document_metadata_id);

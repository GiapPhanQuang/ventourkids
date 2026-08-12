package com.ventourkids.features.aiassistant.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AiKnowledgeSchemaCompatibilityRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AiKnowledgeSchemaCompatibilityRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public AiKnowledgeSchemaCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("""
                    ALTER TABLE IF EXISTS public.ai_knowledge_chunk
                    ADD COLUMN IF NOT EXISTS document_metadata_id uuid
                    """);
            jdbcTemplate.execute("""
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
                    END $$
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_ai_knowledge_chunk_document_metadata
                    ON public.ai_knowledge_chunk(document_metadata_id)
                    """);
        } catch (RuntimeException exception) {
            log.warn("Unable to align AI knowledge chunk document metadata schema; RAG import metadata may be unavailable until Supabase schema is updated", exception);
        }
    }
}

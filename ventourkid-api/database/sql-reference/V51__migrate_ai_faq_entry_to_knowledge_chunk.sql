-- Migrate legacy ai_faq_entry rows into ai_knowledge_chunk when the old table still exists.
DO $$
DECLARE
    faq_row record;
    new_id uuid;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'ai_faq_entry'
    ) THEN
        RETURN;
    END IF;

    FOR faq_row IN
        SELECT id, question, answer, enabled, sort_order, created_at, updated_at
        FROM ai_faq_entry
    LOOP
        new_id := faq_row.id;
        INSERT INTO ai_knowledge_chunk (
            id, chunk_key, section, audience, question, answer,
            enabled, placeholder, sort_order, source_type, source_ref,
            created_at, updated_at
        )
        VALUES (
            new_id,
            'faq-' || new_id::text,
            'FAQ',
            '["guest","parent","school_representative"]',
            faq_row.question,
            faq_row.answer,
            faq_row.enabled,
            FALSE,
            faq_row.sort_order,
            'FAQ',
            new_id::text,
            faq_row.created_at,
            faq_row.updated_at
        )
        ON CONFLICT (chunk_key) DO UPDATE SET
            question = EXCLUDED.question,
            answer = EXCLUDED.answer,
            enabled = EXCLUDED.enabled,
            sort_order = EXCLUDED.sort_order,
            updated_at = EXCLUDED.updated_at;
    END LOOP;
END $$;

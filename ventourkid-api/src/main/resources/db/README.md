# Database schema & reference SQL

`ventourkid-api` **does not use Flyway** (no dependency, no runtime migration tool).

## How schema is managed

1. **JPA entities + Hibernate** (`spring.jpa.hibernate.ddl-auto: none`)
   - Runtime DDL is disabled; apply schema changes manually to Supabase.
2. **Reference SQL** in `database/sql-reference/V*.sql`
   - Documentation and **manual** scripts for data seed, policies, extensions, and changes Hibernate cannot apply safely.
   - Files are **not** auto-applied by the application.

## When to run reference SQL manually

Run scripts in Supabase SQL Editor or via helper scripts (for example `scripts/apply-ai-chatbot-migrations.ps1`) when you need:

- Seed rows (`permissions`, `system_policies`, default chatbot config, …)
- `ALTER TABLE` / indexes / extensions (`pgvector`, …)
- One-off data fixes on an existing database

Apply files in version order (`V1`, `V2`, …). Most statements use `IF NOT EXISTS` / `ON CONFLICT DO NOTHING` so re-running is usually safe.

Recent reference scripts for the DB refactor:

- `V49__system_policies_value_jsonb.sql` — adds `value_jsonb`, migrates `ai_chatbot_config` → `system_policies` (`CHATBOT`)
- `V50__ai_knowledge_chunk_audience_all.sql` — normalizes legacy `audience = 'ALL'` on `ai_knowledge_chunk`
- `V51__migrate_ai_faq_entry_to_knowledge_chunk.sql` — migrates `ai_faq_entry` → `ai_knowledge_chunk` (`source_type=FAQ`)
- `V52__blog_media_library_policy.sql` — seeds `system_policies` `MEDIA_LIBRARY` (blog media catalog JSON); migrates `blog_media_assets` when present
- `V53__ai_message_fk_conversation.sql` — FK `ai_message.conversation_id` → `ai_conversation(id)` CASCADE; FK `ai_conversation.account_id` → `accounts(id)` SET NULL
- `database/sql-reference/V54__notification_core.sql` — in-app notification basic: `notifications`, `notification_recipients` (ADR-01 §5.7; SSE delivery is runtime-only)
- `database/sql-reference/V60__device_tokens.sql` — FCM device tokens (`device_tokens`) for system push

- `V56__face_embedding_source_metadata.sql` - stores source `image_id`/`face_sample_id`, model info, and metadata on `face_embedding`
- `V67__ai_knowledge_chunk_document_metadata.sql` - links RAG knowledge chunks directly to `document_metadata`
- `V74__accompanying_homeroom_teacher_role.sql` - permits `HOMEROOM_TEACHER` (GVCN) in the roster accompanying-role constraint

Consolidated storage (no dedicated tables):

- Chatbot config → `system_policies` code `CHATBOT` (`value_jsonb`)
- FAQ → `ai_knowledge_chunk` (`source_type=FAQ`)
- Blog media catalog → `system_policies` code `MEDIA_LIBRARY` (`value_jsonb` array)
- AI query audit → `audit_logs` (`domain=AI`, `action=QUERY`, `target_type=AI_QUERY`)

After restore/migration, reindex embeddings: `POST /api/v1/admin/ai-chatbot/reindex` (requires `OPENAI_API_KEY`; set `AI_VECTOR_STORE_MODE=pgvector` to persist embeddings in DB).

## Local workflow

1. Stop the Spring Boot app (reduces Supabase connection pool pressure).
2. Run the relevant `V*.sql` or project script against your database.
3. Restart the API and verify the affected feature.

ALTER TABLE ai_chat_query_log
    ADD COLUMN IF NOT EXISTS tool_code VARCHAR(64);

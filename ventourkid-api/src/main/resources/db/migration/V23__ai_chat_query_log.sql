CREATE TABLE IF NOT EXISTS ai_chat_query_log (
    id UUID PRIMARY KEY,
    account_id UUID,
    client_ip VARCHAR(64),
    question_preview VARCHAR(200) NOT NULL,
    response_type VARCHAR(32) NOT NULL,
    grounded BOOLEAN NOT NULL,
    latency_ms INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_ai_chat_query_log_created_at ON ai_chat_query_log (created_at DESC);

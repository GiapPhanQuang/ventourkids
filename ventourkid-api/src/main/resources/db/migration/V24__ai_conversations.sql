CREATE TABLE IF NOT EXISTS ai_conversation (
    id UUID PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL,
    account_id UUID,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_ai_conversation_session_id ON ai_conversation (session_id);

CREATE TABLE IF NOT EXISTS ai_message (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES ai_conversation (id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL,
    content TEXT NOT NULL,
    response_type VARCHAR(32),
    grounded BOOLEAN,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_ai_message_conversation_created
    ON ai_message (conversation_id, created_at ASC);

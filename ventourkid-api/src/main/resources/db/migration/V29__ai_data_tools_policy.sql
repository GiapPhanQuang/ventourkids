INSERT INTO system_policies (id, code, name, category, value_text, description, created_at, updated_at)
VALUES
    ('20000000-0000-4000-8000-00000000000a', 'AI_DATA_TOOLS_ENABLED', 'AI data tools enabled', 'AI', 'false',
     'When true, chatbot may call approved backend data tools (e.g. public tour count) before FAQ/RAG.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

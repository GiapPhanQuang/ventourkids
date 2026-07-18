INSERT INTO system_policies (id, code, name, category, value_text, description, created_at, updated_at)
VALUES
    ('20000000-0000-4000-8000-000000000006', 'AI_CHATBOT_ENABLED', 'AI chatbot enabled', 'AI', 'true', 'Enable or disable AI chatbot globally for web users and guests.', NOW(), NOW()),
    ('20000000-0000-4000-8000-000000000007', 'AI_RESPONSE_LANGUAGE', 'AI response language', 'AI', 'vi', 'Preferred response language for chatbot answers. Use vi for Vietnamese.', NOW(), NOW()),
    ('20000000-0000-4000-8000-000000000008', 'AI_SHOW_SOURCE_REFERENCE', 'Show source reference', 'AI', 'false', 'When false, chatbot hides source disclaimer and source list from UI.', NOW(), NOW()),
    ('20000000-0000-4000-8000-000000000009', 'AI_ROLE_BASED_CONTEXT', 'Use role-based AI context', 'AI', 'false', 'When false, chatbot uses the same public context for all users and guests.', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

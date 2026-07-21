-- system_policies.value_jsonb: structured config (chatbot, media library, retention metadata).
-- Safe to re-run (IF NOT EXISTS / ON CONFLICT).

ALTER TABLE system_policies
    ADD COLUMN IF NOT EXISTS value_jsonb jsonb;

-- Mirror legacy scalar policies into JSON when jsonb is still null.
UPDATE system_policies
SET value_jsonb = to_jsonb(value_text)
WHERE value_jsonb IS NULL
  AND category NOT IN ('AI_CONFIG', 'BLOG', 'RETENTION');

-- Migrate ai_chatbot_config → system_policies (CHATBOT) when the old table still exists.
DO $$
DECLARE
    legacy record;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'ai_chatbot_config'
    ) THEN
        RETURN;
    END IF;

    SELECT * INTO legacy FROM ai_chatbot_config ORDER BY updated_at DESC LIMIT 1;
    IF NOT FOUND THEN
        RETURN;
    END IF;

    INSERT INTO system_policies (
        id, category, code, name, description, value_text, value_jsonb,
        updated_by, created_at, updated_at
    )
    VALUES (
        COALESCE(legacy.id, '40000000-0000-4000-8000-000000000001'::uuid),
        'AI_CONFIG',
        'CHATBOT',
        'AI Chatbot Config',
        'Migrated from ai_chatbot_config',
        legacy.welcome_message,
        jsonb_build_object(
            'welcome_message', legacy.welcome_message,
            'disclaimer', legacy.disclaimer,
            'fallback_message', legacy.fallback_message,
            'system_prompt', legacy.system_prompt,
            'suggested_questions', legacy.suggested_questions
        ),
        legacy.updated_by,
        legacy.created_at,
        legacy.updated_at
    )
    ON CONFLICT (code) DO UPDATE SET
        category = EXCLUDED.category,
        name = EXCLUDED.name,
        description = COALESCE(system_policies.description, EXCLUDED.description),
        value_text = EXCLUDED.value_text,
        value_jsonb = EXCLUDED.value_jsonb,
        updated_by = EXCLUDED.updated_by,
        updated_at = EXCLUDED.updated_at;
END $$;

-- Default CHATBOT row when neither legacy table nor policy row exists.
INSERT INTO system_policies (
    id, category, code, name, description, value_text, value_jsonb, created_at, updated_at
)
VALUES (
    '40000000-0000-4000-8000-000000000001',
    'AI_CONFIG',
    'CHATBOT',
    'AI Chatbot Config',
    'Default AI chatbot configuration',
    'Xin chào! Tôi là trợ lý VentourKids. Bạn có thể hỏi về quy trình, chính sách và hướng dẫn sử dụng nền tảng.',
    jsonb_build_object(
        'welcome_message', 'Xin chào! Tôi là trợ lý VentourKids. Bạn có thể hỏi về quy trình, chính sách và hướng dẫn sử dụng nền tảng.',
        'disclaimer', 'Trợ lý AI chỉ trả lời dựa trên nội dung đã được phê duyệt. Thông tin quan trọng vui lòng xác nhận với đội ngũ vận hành.',
        'fallback_message', 'Xin lỗi, tôi chưa tìm thấy thông tin này trong kho tri thức VentourKids.',
        'system_prompt', 'Bạn là Trợ lý AI VentourKids.' || E'\n' ||
            'Nhiệm vụ: hỗ trợ khách, phụ huynh và đại diện nhà trường hiểu về tour, chính sách, quy trình và an toàn.' || E'\n' ||
            'Giọng điệu: thân thiện, rõ ràng, ngắn gọn, chuyên nghiệp.',
        'suggested_questions', 'VentourKids là gì?' || E'\n' ||
            'Làm sao để liên kết tài khoản con?' || E'\n' ||
            'Quy trình đăng ký tour của nhà trường như thế nào?'
    ),
    NOW(),
    NOW()
)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS ai_chatbot_config (
    id UUID PRIMARY KEY,
    welcome_message TEXT NOT NULL,
    disclaimer TEXT NOT NULL,
    fallback_message TEXT NOT NULL,
    suggested_questions TEXT NOT NULL,
    system_prompt TEXT NOT NULL,
    updated_by UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS ai_faq_entry (
    id UUID PRIMARY KEY,
    question TEXT NOT NULL,
    answer TEXT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS ai_knowledge_document (
    id UUID PRIMARY KEY,
    original_file_name VARCHAR(255) NOT NULL,
    storage_path VARCHAR(500) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    uploaded_by UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

INSERT INTO permissions (id, code, name, description, created_at, updated_at)
VALUES
    ('10000000-0000-4000-8000-0000000000A1', 'AI_CHATBOT_MANAGE', 'Manage AI chatbot', 'Configure chatbot content, FAQ and knowledge documents', NOW(), NOW())
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, granted_at)
SELECT r.id, p.id, NOW()
FROM roles r
JOIN permissions p ON p.code = 'AI_CHATBOT_MANAGE'
WHERE r.code = 'ADMIN'
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO ai_chatbot_config (id, welcome_message, disclaimer, fallback_message, suggested_questions, system_prompt, created_at, updated_at)
VALUES (
    '40000000-0000-4000-8000-000000000001',
    'Xin chào! Tôi là trợ lý VentourKids. Bạn có thể hỏi về quy trình, chính sách và hướng dẫn sử dụng nền tảng.',
    'Trợ lý AI chỉ trả lời dựa trên nội dung đã được phê duyệt. Thông tin quan trọng vui lòng xác nhận với nhà trường hoặc đội ngũ vận hành.',
    'Xin lỗi, tôi chưa tìm thấy thông tin này trong kho tri thức VentourKids.',
    'VentourKids là gì?
Làm sao để liên kết tài khoản con?
Quy trình đăng ký tour của nhà trường như thế nào?',
    'Bạn là Trợ lý AI VentourKids.
Nhiệm vụ: hỗ trợ khách, phụ huynh và đại diện nhà trường hiểu về tour, chính sách, quy trình và an toàn.
Giọng điệu: thân thiện, rõ ràng, ngắn gọn, chuyên nghiệp.',
    NOW(),
    NOW()
)
ON CONFLICT (id) DO NOTHING;

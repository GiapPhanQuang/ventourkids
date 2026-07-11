ALTER TABLE ai_chatbot_config
    ADD COLUMN IF NOT EXISTS system_prompt TEXT;

UPDATE ai_chatbot_config
SET system_prompt = 'Bạn là Trợ lý AI VentourKids.
Nhiệm vụ: hỗ trợ khách, phụ huynh và đại diện nhà trường hiểu về tour, chính sách, quy trình và an toàn.
Giọng điệu: thân thiện, rõ ràng, ngắn gọn, chuyên nghiệp.'
WHERE system_prompt IS NULL OR btrim(system_prompt) = '';

ALTER TABLE ai_chatbot_config
    ALTER COLUMN system_prompt SET NOT NULL;

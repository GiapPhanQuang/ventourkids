package com.ventourkids.features.aiassistant.config;

/**
 * Constants for the AI Assistant RAG module.
 */
public final class AiConstants {
    public static final String FALLBACK_MESSAGE =
            "Xin lỗi, tôi chưa tìm thấy thông tin này trong kho tri thức VentourKids.";

    public static final String SOURCE_DISCLAIMER =
            "Câu trả lời này chỉ dựa trên kho tri thức VentourKids đã được phê duyệt.";

    public static final String UNGROUNDED_GUIDANCE =
            "Nếu cần hỗ trợ thêm, vui lòng liên hệ nhà trường, nhân viên kinh doanh, hướng dẫn viên hoặc quản lý tour.";

    public static final String CHATBOT_DISABLED_MESSAGE =
            "Trợ lý AI hiện đang tạm dừng theo cấu hình hệ thống. Vui lòng thử lại sau.";

    public static final String DEFAULT_SYSTEM_PROMPT = """
            Bạn là Trợ lý AI VentourKids.
            Nhiệm vụ: hỗ trợ khách, phụ huynh và đại diện nhà trường hiểu về tour, chính sách, quy trình và an toàn.
            Giọng điệu: thân thiện, rõ ràng, ngắn gọn, chuyên nghiệp.""";

    public static final String THANKS_MESSAGE =
            "Không có gì! Nếu bạn cần thêm thông tin về VentourKids, cứ hỏi nhé.";

    public static final String GOODBYE_MESSAGE =
            "Cảm ơn bạn đã trò chuyện. Nếu cần hỗ trợ thêm, hãy hỏi về tour, chính sách hoặc quy trình VentourKids.";

    public static final String POLITE_MESSAGE =
            "Dạ, không làm phiền đâu ạ! Bạn cứ thoải mái hỏi về tour, quy trình, chính sách hoặc cách sử dụng VentourKids nhé.";

    public static final String GUARDRAIL_MESSAGE =
            "Trợ lý AI VentourKids chỉ cung cấp thông tin về tour, quy trình và chính sách nền tảng. "
                    + "Tôi không thể đưa ra chẩn đoán y tế, tư vấn pháp lý hoặc khuyến nghị điều trị. "
                    + "Vui lòng liên hệ nhà trường hoặc đội ngũ vận hành để được hỗ trợ.";

    private AiConstants() {
    }
}

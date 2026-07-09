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

    private AiConstants() {
    }
}

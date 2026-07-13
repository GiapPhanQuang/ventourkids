package com.ventourkids.management.activity.entity;

/**
 * Phân loại activity (ADR-BOOKING-student-pickup-dropoff-and-school-anchor).
 * <ul>
 *   <li>{@link #NORMAL} — hoạt động tham quan bình thường trong danh mục (mặc định).</li>
 *   <li>{@link #PICKUP} / {@link #DROPOFF} — activity HỆ THỐNG "đón/trả học sinh tại trường",
 *       gắn với destination-neo của trường; KHÔNG hiện trong danh mục chọn hoạt động, được tự
 *       chèn (khoá) vào mọi đề xuất. Dùng cho điểm danh + tracking sau này.</li>
 * </ul>
 */
public enum ActivityKind {
    NORMAL,
    PICKUP,
    DROPOFF
}

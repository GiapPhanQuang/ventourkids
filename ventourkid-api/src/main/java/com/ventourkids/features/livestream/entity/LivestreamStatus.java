package com.ventourkids.features.livestream.entity;

/**
 * Trạng thái của một phiên livestream.
 *
 * <ul>
 *   <li>{@link #PENDING}  — Room đã được tạo nhưng Guide chưa publish media.</li>
 *   <li>{@link #LIVE}     — Guide đang phát sóng trực tiếp.</li>
 *   <li>{@link #ENDED}    — Livestream đã kết thúc và (nếu có) recording đã được upload lên S3.</li>
 *   <li>{@link #ERROR}    — Xảy ra lỗi trong quá trình xử lý Egress / S3 upload.</li>
 * </ul>
 */
public enum LivestreamStatus {
    PENDING,
    LIVE,
    ENDED,
    ERROR
}

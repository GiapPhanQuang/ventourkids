package com.ventourkids.features.booking.entity;

/**
 * Contract status, independent from BookingStatus.
 * Đường chuẩn hiện tại: APPROVED_FOR_SIGNING (shell) → SIGNED → finalize.
 * DRAFT / PENDING_REVIEW còn dùng cho API legacy và dữ liệu cũ.
 */
public enum ContractStatus {
    DRAFT,
    /** Legacy — chờ Tour Manager duyệt nội dung trước khi ký. */
    PENDING_REVIEW,
    /** Shell sẵn upload bản ký, hoặc (legacy) nội dung đã duyệt. */
    APPROVED_FOR_SIGNING,
    /** Bản scan có chữ ký + đóng dấu đã đính kèm. */
    SIGNED,
    /** Hủy chuyến sau khi đã ký — giữ file ký làm chứng từ. */
    TERMINATED,
    REJECTED,
    /** @deprecated legacy (vòng đời cũ duyệt-sau-ký) — dữ liệu cũ map sang PENDING_REVIEW bằng V21. */
    @Deprecated
    SUBMITTED,
    /** @deprecated legacy — dữ liệu cũ map sang SIGNED bằng V21. */
    @Deprecated
    APPROVED
}

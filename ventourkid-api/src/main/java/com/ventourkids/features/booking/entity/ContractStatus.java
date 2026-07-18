package com.ventourkids.features.booking.entity;

/**
 * Contract status, independent from BookingStatus. Vòng đời mới (ADR-ALT-02, duyệt TRƯỚC khi ký):
 * DRAFT → (submit-review) → PENDING_REVIEW hoặc auto APPROVED_FOR_SIGNING → (đính bản scan ký)
 * → SIGNED → finalize (booking chuyển trạng thái, contract giữ SIGNED).
 * TM reject khi PENDING_REVIEW → quay về DRAFT kèm rejectionReason (không còn trạng thái cụt).
 */
public enum ContractStatus {
    DRAFT,
    /** Chờ Tour Manager duyệt NỘI DUNG trước khi in/ký (chưa có file scan). */
    PENDING_REVIEW,
    /** Nội dung đã duyệt (hoặc auto-approve vì khớp template chuẩn) — được phép in, ký, đính scan. */
    APPROVED_FOR_SIGNING,
    /** Bản scan có chữ ký + đóng dấu đã đính kèm. Trạng thái cuối của contract. */
    SIGNED,
    REJECTED,
    /** @deprecated legacy (vòng đời cũ duyệt-sau-ký) — dữ liệu cũ map sang PENDING_REVIEW bằng V21. */
    @Deprecated
    SUBMITTED,
    /** @deprecated legacy — dữ liệu cũ map sang SIGNED bằng V21. */
    @Deprecated
    APPROVED
}

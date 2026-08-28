package com.ventourkids.features.booking.entity;

/** Who caused the late tour cancellation — drives refund suggestion. */
public enum TourCancellationGrounds {
    /** Bên A (nhà trường) hủy — áp dụng band ngày. */
    SCHOOL,
    /** Lỗi Bên B — hoàn gần như toàn bộ. */
    OPERATOR_FAULT,
    /** Bất khả kháng — hoàn gần như toàn bộ. */
    FORCE_MAJEURE
}

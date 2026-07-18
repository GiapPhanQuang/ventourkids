package com.ventourkids.features.booking.entity;

/**
 * Nguồn của quyết định chấp nhận/từ chối một BookingVersion — audit cho kênh OFFLINE
 * nơi sale ghi nhận hộ quyết định của trường (ADR-ALT-02).
 */
public enum ProposalDecisionSource {
    /** Trường tự bấm trên hệ thống (kênh ONLINE). */
    SCHOOL_ONLINE,
    /** Sale ghi nhận hộ (kênh OFFLINE) — hiện chỉ dùng cho chiều TỪ CHỐI, lý do bắt buộc. */
    SALES_RECORDED,
    /** Chấp nhận thông qua bản hợp đồng đã ký + đóng dấu (kênh OFFLINE, contract-as-acceptance). */
    CONTRACT_SIGNED
}

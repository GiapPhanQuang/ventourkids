package com.ventourkids.features.booking.entity;

/**
 * Kênh của booking — quyết định ai được kích hoạt các bước quyết định (ADR-ALT-01/02).
 * ONLINE: trường dùng hệ thống, tự accept/reject đề xuất.
 * OFFLINE: trường không dùng hệ thống — sale tạo/sở hữu booking, trường quyết định qua
 * điện thoại/email; chấp nhận đề xuất chỉ qua bản hợp đồng ký (contract-as-acceptance).
 */
public enum BookingChannel {
    ONLINE,
    OFFLINE
}

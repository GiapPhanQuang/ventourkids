package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.BookingTransferHistory;

import java.util.UUID;

/**
 * ADR-ALT-ASSIGN: Sự kiện bắn ra sau mỗi lần gán/chuyển giao booking.
 * Listeners sẽ gửi thông báo cho Sale cũ, Sale mới và Nhà trường.
 *
 * @param bookingId       ID của Booking bị thay đổi
 * @param fromSalesId     ID của Sale cũ (null nếu lần gán đầu tiên)
 * @param toSalesId       ID của Sale mới (null nếu auto-assign thất bại)
 * @param assignmentType  Loại sự kiện (AUTO_ASSIGN, SALE_DECLINE, MANAGER_REASSIGN)
 * @param triggeredByAccountId Account ID của người kích hoạt (null khi System tự gán)
 */
public record BookingAssignedEvent(
        UUID bookingId,
        UUID fromSalesId,
        UUID toSalesId,
        BookingTransferHistory.AssignmentType assignmentType,
        UUID triggeredByAccountId) {
}

package com.ventourkids.features.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * ADR-ALT-ASSIGN: Lịch sử mỗi lần gán/chuyển giao Booking giữa các Sale.
 * Ghi lại cả 3 loại sự kiện:
 * - AUTO_ASSIGN: hệ thống tự gán khi booking được tạo (kênh ONLINE) hoặc sau khi Sale từ chối.
 * - SALE_DECLINE: Sale bấm "Bận / Từ chối", kích hoạt auto-assign sang người tiếp theo.
 * - MANAGER_REASSIGN: Manager chủ động chuyển booking sang Sale khác.
 */
@Entity
@Table(name = "booking_transfer_histories")
public class BookingTransferHistory {

    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    /** Sale cũ. NULL khi lần gán đầu tiên (booking chưa có ai nhận). */
    @Column(name = "from_sales_profile_id")
    private UUID fromSalesProfileId;

    /** Sale mới. NULL nếu auto-assign thất bại (tất cả Sale đều đã từ chối). */
    @Column(name = "to_sales_profile_id")
    private UUID toSalesProfileId;

    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_type", nullable = false, length = 30)
    private AssignmentType assignmentType;

    /** Tài khoản người kích hoạt. NULL khi do System tự động (AUTO_ASSIGN). */
    @Column(name = "triggered_by_account_id")
    private UUID triggeredByAccountId;

    @Column(name = "reason", length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public enum AssignmentType {
        /** Hệ thống tự động gán khi Booking được tạo hoặc sau khi Sale từ chối. */
        AUTO_ASSIGN,
        /** Sale bấm "Từ chối/Bận" → kích hoạt auto-assign sang người tiếp theo. */
        SALE_DECLINE,
        /** Manager chủ động chuyển booking sang một Sale cụ thể. */
        MANAGER_REASSIGN
    }

    public BookingTransferHistory() {
    }

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    // --- factory methods ---

    public static BookingTransferHistory ofAutoAssign(UUID bookingId, UUID fromSalesProfileId, UUID toSalesProfileId) {
        BookingTransferHistory h = new BookingTransferHistory();
        h.bookingId = bookingId;
        h.fromSalesProfileId = fromSalesProfileId;
        h.toSalesProfileId = toSalesProfileId;
        h.assignmentType = AssignmentType.AUTO_ASSIGN;
        return h;
    }

    public static BookingTransferHistory ofSaleDecline(UUID bookingId, UUID fromSalesProfileId, UUID toSalesProfileId,
            UUID actorAccountId, String reason) {
        BookingTransferHistory h = new BookingTransferHistory();
        h.bookingId = bookingId;
        h.fromSalesProfileId = fromSalesProfileId;
        h.toSalesProfileId = toSalesProfileId;
        h.assignmentType = AssignmentType.SALE_DECLINE;
        h.triggeredByAccountId = actorAccountId;
        h.reason = reason;
        return h;
    }

    public static BookingTransferHistory ofManagerReassign(UUID bookingId, UUID fromSalesProfileId,
            UUID toSalesProfileId, UUID managerAccountId, String reason) {
        BookingTransferHistory h = new BookingTransferHistory();
        h.bookingId = bookingId;
        h.fromSalesProfileId = fromSalesProfileId;
        h.toSalesProfileId = toSalesProfileId;
        h.assignmentType = AssignmentType.MANAGER_REASSIGN;
        h.triggeredByAccountId = managerAccountId;
        h.reason = reason;
        return h;
    }

    // --- getters ---

    public UUID getId() { return id; }
    public UUID getBookingId() { return bookingId; }
    public UUID getFromSalesProfileId() { return fromSalesProfileId; }
    public UUID getToSalesProfileId() { return toSalesProfileId; }
    public AssignmentType getAssignmentType() { return assignmentType; }
    public UUID getTriggeredByAccountId() { return triggeredByAccountId; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}

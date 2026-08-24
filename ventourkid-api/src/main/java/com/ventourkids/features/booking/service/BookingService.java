package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.BookingStatusHistoryResponse;
import com.ventourkids.features.booking.dto.BookingTransferHistoryResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;
import com.ventourkids.features.booking.dto.SalesStaffOptionResponse;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface BookingService {
    /**
     * @param actorProfileId the school-representative or sales-staff profile id of the creator
     * @param actorRole      "SCHOOL_REPRESENTATIVE" or "SALES_STAFF" (BR-02)
     */
    BookingResponse create(CreateBookingRequest req, UUID actorProfileId, String actorRole, UUID actorAccountId);

    /** BR-49 ownership scoping applied by the caller (controller) via actorProfileId/actorRoles. */
    BookingResponse findById(UUID id, UUID actorProfileId, Set<String> actorRoles);

    List<BookingResponse> findAll(UUID actorProfileId, Set<String> actorRoles);

    /**
     * @deprecated ADR-ALT-ASSIGN: Booking ONLINE được auto-assign khi tạo; claim thủ công
     * không còn cần thiết cho luồng chính. Giữ lại để tương thích với các booking cũ ở hàng đợi.
     */
    @Deprecated
    BookingResponse claim(UUID id, UUID salesProfileId, UUID actorAccountId);

    /**
     * @deprecated ADR-ALT-ASSIGN: Thay bằng {@link #reassign} cho Manager.
     * Giữ lại để tương thích ngược với các booking cũ chưa có người nhận.
     */
    @Deprecated
    BookingResponse assign(UUID id, UUID salesStaffProfileId, Set<String> actorRoles, UUID actorAccountId);

    /** Active Sales Staff options for Tour Manager assignment/reassignment picker. */
    List<SalesStaffOptionResponse> listAssignableSalesStaff(Set<String> actorRoles);

    List<SalesStaffOptionResponse> listAssignableOperators(Set<String> actorRoles);

    /**
     * ADR-ALT-ASSIGN: Sale từ chối booking (bận). Hệ thống ghi nhận Sale này vào danh sách
     * loại trừ và tự động tìm Sale tiếp theo theo load-balancing.
     * Cho phép từ chối ở bất kỳ trạng thái nào (PENDING, IN_CONSULTATION…).
     * Lý do bắt buộc để audit trên lịch sử chuyển giao.
     */
    BookingResponse decline(UUID id, UUID salesProfileId, UUID actorAccountId, String reason);

    /**
     * ADR-ALT-ASSIGN: Manager chủ động chuyển booking sang một Sale cụ thể (override round-robin).
     * Thông báo được gửi cho cả Sale cũ và Sale mới.
     *
     * @param bookingId        ID của Booking cần chuyển
     * @param toSalesProfileId ID của Sales Staff nhận booking mới
     * @param managerAccountId Account ID của Manager thực hiện
     * @param reason           Lý do chuyển giao (bắt buộc)
     * @param actorRoles       Roles của actor (phải chứa TOUR_MANAGER hoặc ADMIN)
     */
    BookingResponse reassign(UUID bookingId, UUID toSalesProfileId, UUID managerAccountId, String reason,
            Set<String> actorRoles);

    /**
     * ADR-ALT-02 — kênh OFFLINE: sale ghi nhận hộ việc trường TỪ CHỐI đề xuất (lý do bắt buộc);
     * version SENT → VOID, booking → IN_CONSULTATION. Chấp nhận không có đường ghi nhận hộ —
     * chỉ qua hợp đồng ký (contract-as-acceptance).
     */
    BookingResponse recordRejection(UUID id, String reason, UUID salesProfileId, UUID actorAccountId);

    /** BR-13 — validates the active BookingVersion's Contract is APPROVED before confirming. */
    BookingResponse cancel(UUID id, String reason, Set<String> actorRoles, UUID actorAccountId);

    BookingResponse cancel(UUID id, String reason, String requestedBy, String requestChannel,
            Set<String> actorRoles, UUID actorAccountId);

    /** BR-118 — full status transition history for the timeline UI. */
    List<BookingStatusHistoryResponse> findHistory(UUID bookingId, UUID actorProfileId, Set<String> actorRoles);

    /** Manager/Admin audit feed for booking assignment and reassignment events. */
    List<BookingTransferHistoryResponse> findTransferHistory(Set<String> actorRoles);
}

package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.dto.BookingResponse;
import com.ventourkids.features.booking.dto.BookingStatusHistoryResponse;
import com.ventourkids.features.booking.dto.CreateBookingRequest;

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

    BookingResponse claim(UUID id, UUID salesProfileId, UUID actorAccountId);

    /**
     * Sales Staff declines a booking round-robin assigned to them (only while still PENDING, i.e. before
     * they start working it) — it is reassigned to the next Sales Staff in the rotation. Creating a
     * proposal instead is what implicitly "accepts" the assignment, so there is no separate claim step.
     */
    BookingResponse decline(UUID id, UUID salesProfileId, UUID actorAccountId);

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
}

package com.ventourkids.management.operationplan.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Hàng đợi self-claim + "của tôi" (EDS-002 §5) — nhẹ hơn OperationPlanDetailResponse.
 * {@code schoolName}/{@code tourName}/{@code expectedStudentCount} resolve best-effort từ booking
 * (EDS-003 §3.1 — cột hiển thị trên DataGrid); null nếu booking/school/package không resolve được,
 * KHÔNG chặn danh sách.
 */
public record OperationPlanSummaryResponse(
        UUID id,
        UUID bookingId,
        String status,
        LocalDate plannedDate,
        UUID leadOperatorStaffProfileId,
        String schoolName,
        String tourName,
        Integer expectedStudentCount,
        Integer expectedTeacherCount,
        Integer expectedParentCount,
        Integer expectedTourGuideCount) {
}

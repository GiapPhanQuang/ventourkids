package com.ventourkids.features.attendance.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Tour trong danh sách "tour đang quản lý" của HDV/GV. {@code tourId} là operation_plans.id nên
 * {@code status} phải là trạng thái điều hành (operation_plans.status), không phải trạng thái
 * booking — trước đây trả b.status khiến UI hiện "CONFIRMED" cho một kế hoạch còn PLANNING.
 * {@code bookingStatus} giữ lại trạng thái booking cho client nào cần.
 */
public record ActiveAttendanceTourResponse(
        UUID tourId,
        String tourName,
        String status,
        String bookingStatus,
        LocalDate tourDate,
        UUID schoolId,
        String schoolName,
        int rosterCount
) {
}

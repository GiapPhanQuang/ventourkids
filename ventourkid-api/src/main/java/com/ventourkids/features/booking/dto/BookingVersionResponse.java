package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.management.activity.entity.ActivityKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingVersionResponse(
        UUID id,
        UUID bookingId,
        int versionNo,
        BookingVersionStatus status,
        int numberOfStudents,
        int numberOfTeachers,
        int numberOfParents,
        int numberOfTourGuides,
        int numberOfTrackers,
        /** Tổng hợp từ {@code vehicles} cho tương thích hiển thị cũ (nhiều loại xe: xem {@code vehicles}). */
        int numberOfVehicles,
        /** Tóm tắt loại xe cho tương thích cũ (nhiều loại xe: xem {@code vehicles}). */
        String vehicleType,
        BigDecimal pricePerStudent,
        BigDecimal depositPercent,
        BigDecimal depositAmount,
        String otherInfo,
        List<VehicleLine> vehicles,
        List<ItineraryItem> itineraryItems,
        Instant createdAt,
        Instant updatedAt) {

    /** Một dòng xe của đề xuất — nhiều loại xe/chuyến (ADR-BOOKING-multiple-vehicle-types-in-proposal). */
    public record VehicleLine(String vehicleType, int quantity, String note) {
    }

    /** Resolved itinerary slot: activity + destination names for display. */
    public record ItineraryItem(
            ActivityKind kind,
            UUID activityId,
            String activityName,
            UUID destinationId,
            String destinationName,
            Instant startDatetime,
            String title,
            String description,
            /** Nội dung chung của Activity trong danh mục (Activity.detail) — tách khỏi description
             * riêng của bước lịch trình này; FE hiện cả hai, không cái nào thay cái nào. */
            String activityDetail) {
    }
}

package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        /** Human-friendly name = school name + up to 2 notable destinations (from the latest proposal). */
        String displayName,
        BookingStatus status,
        /** ONLINE: trường dùng hệ thống; OFFLINE: sale quản lý toàn bộ (ADR-ALT-01). */
        BookingChannel channel,
        UUID tourPackageId,
        UUID schoolRepresentativeProfileId,
        UUID salesStaffProfileId,

        // --- Nhà trường (party — giải quyết từ profile → school để sale xem đủ khi mở booking) ---
        UUID schoolId,
        String schoolName,
        String schoolAddress,
        String schoolPhone,
        String schoolEmail,

        // --- Người liên hệ / đại diện hiện tại của trường (seat) ---
        String representativeName,
        String representativePositionTitle,
        String contactPhone,
        String contactEmail,
        /** false = người liên hệ do sale quản lý, trường chưa có tài khoản hệ thống (kênh OFFLINE). */
        boolean representativeHasAccount,

        /** Tên NV kinh doanh đang phụ trách (null nếu chưa phân). */
        String salesStaffName,

        /** Kế hoạch vận hành gắn booking — null nếu booking chưa xác nhận / chưa có plan. */
        UUID operationPlanId,

        /** Lead operator của kế hoạch vận hành — null nếu chưa có plan hoặc chưa nhận. */
        UUID operatorStaffProfileId,
        String operatorStaffName,

        /** Status of linked operation plan — null if booking has no plan yet. */
        String operationPlanStatus,

        /** When the school confirmed final student headcount on the operation plan (null if not yet). */
        Instant schoolRosterConfirmedAt,

        // --- Slot đón/trả HS tại trường. ID giữ legacy; mô hình mới dùng kind PICKUP/DROPOFF trong proposal. ---
        UUID pickupActivityId,
        String pickupActivityName,
        UUID dropoffActivityId,
        String dropoffActivityName,

        int expectedStudentCount,
        int expectedTeacherCount,
        int expectedParentCount,
        String targetGrade,
        LocalDate desiredTourDate,
        String specialRequirements,
        Instant createdAt,
        Instant updatedAt,
        /** True after the contract is signed/finalized — sales owner can no longer be changed. */
        boolean salesTransferLocked) {
}

package com.ventourkids.features.booking.dto;

import com.ventourkids.features.booking.entity.BookingChannel;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public class CreateBookingRequest {
    /** Kênh booking (ADR-ALT-01) — mặc định ONLINE; OFFLINE chỉ dành cho SALES_STAFF tạo hộ trường. */
    private BookingChannel channel;
    /** Optional — Tour Package Management module chưa tồn tại; booking có thể tạo trước khi gắn gói tour. */
    private UUID tourPackageId;

    @Min(0)
    private int expectedStudentCount;

    @Min(0)
    private int expectedTeacherCount;

    @Min(0)
    private int expectedParentCount;

    @Min(0)
    private int expectedTourGuideCount;

    @NotBlank
    private String targetGrade;

    @NotNull
    @Future
    private LocalDate desiredTourDate;

    @Size(max = 2000)
    private String specialRequirements;

    /** Required only when the creator is SALES_STAFF acting on behalf of a school (UC-SAL-01). */
    private UUID schoolRepresentativeProfileId;

    public BookingChannel getChannel() {
        return channel;
    }

    public void setChannel(BookingChannel channel) {
        this.channel = channel;
    }

    public UUID getSchoolRepresentativeProfileId() {
        return schoolRepresentativeProfileId;
    }

    public void setSchoolRepresentativeProfileId(UUID schoolRepresentativeProfileId) {
        this.schoolRepresentativeProfileId = schoolRepresentativeProfileId;
    }

    public UUID getTourPackageId() {
        return tourPackageId;
    }

    public void setTourPackageId(UUID tourPackageId) {
        this.tourPackageId = tourPackageId;
    }

    public int getExpectedStudentCount() {
        return expectedStudentCount;
    }

    public void setExpectedStudentCount(int expectedStudentCount) {
        this.expectedStudentCount = expectedStudentCount;
    }

    public int getExpectedTeacherCount() {
        return expectedTeacherCount;
    }

    public void setExpectedTeacherCount(int expectedTeacherCount) {
        this.expectedTeacherCount = expectedTeacherCount;
    }

    public int getExpectedParentCount() {
        return expectedParentCount;
    }

    public void setExpectedParentCount(int expectedParentCount) {
        this.expectedParentCount = expectedParentCount;
    }

    public int getExpectedTourGuideCount() {
        return expectedTourGuideCount;
    }

    public void setExpectedTourGuideCount(int expectedTourGuideCount) {
        this.expectedTourGuideCount = expectedTourGuideCount;
    }

    public String getTargetGrade() {
        return targetGrade;
    }

    public void setTargetGrade(String targetGrade) {
        this.targetGrade = targetGrade;
    }

    public LocalDate getDesiredTourDate() {
        return desiredTourDate;
    }

    public void setDesiredTourDate(LocalDate desiredTourDate) {
        this.desiredTourDate = desiredTourDate;
    }

    public String getSpecialRequirements() {
        return specialRequirements;
    }

    public void setSpecialRequirements(String specialRequirements) {
        this.specialRequirements = specialRequirements;
    }
}

package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public class CreateBookingRequest {
    /** Optional — Tour Package Management module chưa tồn tại; booking có thể tạo trước khi gắn gói tour. */
    private UUID tourPackageId;

    @Min(1)
    @Max(1000)
    private int expectedStudentCount;

    @NotBlank
    private String targetGrade;

    @NotNull
    @Future
    private LocalDate desiredTourDate;

    @Size(max = 2000)
    private String specialRequirements;

    /** Required only when the creator is SALES_STAFF acting on behalf of a school (UC-SAL-01). */
    private UUID schoolRepresentativeProfileId;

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

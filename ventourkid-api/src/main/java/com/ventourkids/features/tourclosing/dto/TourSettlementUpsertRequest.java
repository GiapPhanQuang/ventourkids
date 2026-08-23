package com.ventourkids.features.tourclosing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record TourSettlementUpsertRequest(
        @Min(0) @Max(5000) Integer billedStudents,
        @Min(0) @Max(5000) Integer billedTeachers,
        @Min(0) @Max(5000) Integer billedParents,
        @Size(max = 3000) String note,
        boolean confirm
) {
}

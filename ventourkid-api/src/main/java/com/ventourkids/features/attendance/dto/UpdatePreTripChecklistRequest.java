package com.ventourkids.features.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record UpdatePreTripChecklistRequest(
        @Valid @NotNull List<Item> items,
        boolean confirm
) {
    public record Item(
            @NotNull UUID id,
            boolean checked,
            @Size(max = 1000) String note
    ) {
    }
}

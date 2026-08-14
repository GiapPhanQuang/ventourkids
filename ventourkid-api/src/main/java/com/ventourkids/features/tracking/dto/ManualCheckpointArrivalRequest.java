package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Field fallback when GPS/geofence cannot confirm that a vehicle reached a stop.
 * The reason is retained with the audit event; this must not be used to rewrite GPS data.
 */
public record ManualCheckpointArrivalRequest(
        @NotBlank(message = "Lý do xác nhận thủ công là bắt buộc")
        @Size(max = 500, message = "Lý do xác nhận tối đa 500 ký tự")
        String reason) {
}

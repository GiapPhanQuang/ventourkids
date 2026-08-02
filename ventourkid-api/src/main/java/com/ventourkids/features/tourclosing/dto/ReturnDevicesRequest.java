package com.ventourkids.features.tourclosing.dto;

import java.util.List;
import java.util.UUID;

/**
 * Return GPS devices for the tour.
 * Provide {@code qrPayload} (scan), and/or {@code deviceCodes} (manual), and/or {@code assignmentIds}.
 * Matching devices assigned to this plan are unassigned and marked returned; gate auto-OK when all done.
 */
public record ReturnDevicesRequest(
        List<UUID> assignmentIds,
        List<String> deviceCodes,
        /** Raw QR string from device sticker / encrypted token. */
        String qrPayload
) {
}

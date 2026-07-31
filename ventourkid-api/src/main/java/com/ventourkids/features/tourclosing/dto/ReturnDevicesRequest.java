package com.ventourkids.features.tourclosing.dto;

import java.util.List;
import java.util.UUID;

/**
 * Return GPS devices for the tour. Provide assignment ids and/or device codes.
 * Active assignments matching either list are unassigned.
 */
public record ReturnDevicesRequest(
        List<UUID> assignmentIds,
        List<String> deviceCodes
) {
}

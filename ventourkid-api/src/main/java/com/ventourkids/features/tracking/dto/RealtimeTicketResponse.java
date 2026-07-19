package com.ventourkids.features.tracking.dto;

import java.time.Instant;

public record RealtimeTicketResponse(String ticket, String streamUrl, Instant expiresAt) {
}

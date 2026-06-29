package com.ventourkids.features.livestream.dto;

import com.ventourkids.features.livestream.entity.InteractionType;

import java.time.Instant;
import java.util.UUID;

/**
 * Thông tin một tương tác trong phòng livestream trả về cho client.
 *
 * @param id        UUID của tương tác.
 * @param sessionId UUID của phiên livestream.
 * @param userId    UUID của Viewer đã gửi.
 * @param type      Loại tương tác (CHAT/REACTION).
 * @param payload   Nội dung.
 * @param createdAt Thời điểm gửi.
 */
public record LivestreamInteractionResponse(
        UUID id,
        UUID sessionId,
        UUID userId,
        String senderName,
        String senderRole,
        InteractionType type,
        String payload,
        Instant createdAt
) {}

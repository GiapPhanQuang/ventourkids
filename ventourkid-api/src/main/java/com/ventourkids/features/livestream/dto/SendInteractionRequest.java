package com.ventourkids.features.livestream.dto;

import com.ventourkids.features.livestream.entity.InteractionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request body cho API gửi tương tác ({@code POST /api/v1/livestreams/interactions}).
 *
 * <p>Viewer gửi request này để chat hoặc gửi reaction trong phòng livestream.</p>
 *
 * @param sessionId UUID của phiên livestream đang tham gia.
 * @param type      Loại tương tác: {@link InteractionType#CHAT} hoặc {@link InteractionType#REACTION}.
 * @param payload   Nội dung — tin nhắn hoặc tên emoji. Tối đa 500 ký tự.
 */
public record SendInteractionRequest(
        @NotNull(message = "sessionId is required")
        UUID sessionId,

        @NotNull(message = "type is required")
        InteractionType type,

        @NotBlank(message = "payload must not be blank")
        @Size(max = 500, message = "payload must not exceed 500 characters")
        String payload,
        
        String senderName,
        
        String senderRole
) {}

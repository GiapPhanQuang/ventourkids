package com.ventourkids.features.livestream.dto;

import java.util.UUID;

/**
 * Response trả về sau khi khởi tạo hoặc join livestream thành công.
 *
 * <p>Client (Tour Guide hoặc Viewer) dùng {@code token} để kết nối trực tiếp
 * với LiveKit Server thông qua WebRTC SDK (mobile/web).</p>
 *
 * @param sessionId UUID của {@link com.ventourkids.features.livestream.entity.LivestreamSession}.
 * @param token     LiveKit Access Token JWT — được dùng để kết nối SDK.
 * @param wsUrl     WebSocket URL của LiveKit Server (từ config).
 */
public record LivestreamTokenResponse(
        UUID sessionId,
        String token,
        String wsUrl,
        String scheduleWarning
) {}

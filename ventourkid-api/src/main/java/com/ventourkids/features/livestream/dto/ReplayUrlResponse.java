package com.ventourkids.features.livestream.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Presigned S3 URL để phát lại video recording của một phiên livestream.
 *
 * <p>Trả về khi gọi {@code GET /api/v1/livestreams/sessions/{sessionId}/replay-url}.</p>
 *
 * @param sessionId    UUID của phiên.
 * @param presignedUrl HTTPS URL có chữ ký — dùng trực tiếp làm {@code src} cho {@code <video>}.
 * @param expiresAt    Thời điểm URL hết hạn (UTC). Frontend dùng để tự-refresh trước khi hết hạn.
 * @param title        Tiêu đề phiên (để hiển thị trên player).
 * @param startedAt    Thời điểm bắt đầu phát sóng.
 * @param endedAt      Thời điểm kết thúc phát sóng.
 * @param durationSeconds Thời lượng tính bằng giây.
 */
public record ReplayUrlResponse(
        UUID sessionId,
        String presignedUrl,
        Instant expiresAt,
        String title,
        Instant startedAt,
        Instant endedAt,
        long durationSeconds,
        Instant recordingReadyAt,
        Instant recordingRetentionExpiresAt,
        Integer recordingRetentionDays,
        String recordingRetentionPolicy
) {}

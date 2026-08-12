package com.ventourkids.features.livestream.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;

import java.time.Instant;
import java.util.UUID;

/**
 * Thông tin tóm tắt của một phiên livestream đã kết thúc — dùng cho tính năng xem lại (VOD Replay).
 *
 * <p>Trả về cho client khi gọi {@code GET /api/v1/livestreams/{tourId}/replays}.</p>
 *
 * @param id              UUID của phiên.
 * @param tourId          UUID của tour tương ứng.
 * @param guideId         UUID của Guide phát sóng.
 * @param title           Tiêu đề phiên (có thể null nếu Guide không nhập).
 * @param description     Mô tả phiên (có thể null).
 * @param thumbnailUrl    Thumbnail dạng base64 (có thể null).
 * @param startedAt       Thời điểm bắt đầu phát sóng.
 * @param endedAt         Thời điểm kết thúc phát sóng.
 * @param durationSeconds Thời lượng tính bằng giây (endedAt - startedAt). -1 nếu không tính được.
 * @param hasRecording    true nếu s3Url đã được cập nhật (Egress hoàn thành).
 * @param recordingStatus READY | PROCESSING | UNAVAILABLE
 */
public record ReplaySessionResponse(
        UUID id,
        UUID tourId,
        UUID operationPlanItemId,
        UUID guideId,
        UUID operationVehicleId,
        UUID checkpointId,
        LivestreamAudienceScope audienceScope,
        String title,
        String description,
        String thumbnailUrl,
        Instant startedAt,
        Instant endedAt,
        long durationSeconds,
        @JsonProperty("hasRecording") boolean hasRecording,
        String recordingStatus,
        Instant recordingReadyAt,
        Instant recordingRetentionExpiresAt,
        Integer recordingRetentionDays,
        String recordingRetentionPolicy
) {}

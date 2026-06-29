package com.ventourkids.features.livestream.dto;

import com.ventourkids.features.livestream.entity.LivestreamStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Thông tin tóm tắt của một phiên livestream — trả về cho client.
 *
 * <p>Không bao gồm dữ liệu nhạy cảm như {@code egressId}.</p>
 *
 * @param id           UUID của phiên.
 * @param tourId       UUID của tour tương ứng.
 * @param guideId      UUID của Guide phát sóng.
 * @param status       Trạng thái hiện tại.
 * @param viewerCount  Số người đang xem.
 * @param s3Url        URL S3 nếu đã có recording (null nếu chưa).
 * @param startedAt    Thời điểm bắt đầu (null nếu chưa bắt đầu).
 * @param endedAt      Thời điểm kết thúc (null nếu đang phát).
 */
public record LivestreamSessionResponse(
        UUID id,
        UUID tourId,
        UUID guideId,
        String title,
        String description,
        LivestreamStatus status,
        int viewerCount,
        String s3Url,
        String thumbnailUrl,
        Instant startedAt,
        Instant endedAt
) {}

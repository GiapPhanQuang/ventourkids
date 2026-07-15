package com.ventourkids.features.media.event;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.util.UUID;

/**
 * Payload for media-domain Kafka events.
 *
 * <p>Event types published to {@code media.events}:
 * <ul>
 *   <li>{@code MEDIA_UPLOADED} - new media item stored and queued/processed</li>
 *   <li>{@code MEDIA_APPROVED} - moderator approved</li>
 *   <li>{@code MEDIA_REJECTED} - moderator rejected</li>
 *   <li>{@code MEDIA_HIDDEN} - hidden by policy</li>
 *   <li>{@code MEDIA_DELETED_BY_POLICY} - deleted by policy</li>
 *   <li>{@code MEDIA_FACE_PROCESSED} - face recognition finished</li>
 * </ul>
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MediaEventPayload(
        UUID mediaId,
        UUID tourId,
        UUID uploaderAccountId,
        String mediaType,
        String status,
        String faceProcessingStatus,
        Integer detectedFaceCount,
        String moderationDecision,
        String rejectionReason
) {
}

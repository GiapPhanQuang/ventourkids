package com.ventourkids.features.media.event;

import com.fasterxml.jackson.annotation.JsonInclude;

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
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private UUID mediaId;
        private UUID tourId;
        private UUID uploaderAccountId;
        private String mediaType;
        private String status;
        private String faceProcessingStatus;
        private Integer detectedFaceCount;
        private String moderationDecision;
        private String rejectionReason;

        private Builder() {}

        public Builder mediaId(UUID mediaId) { this.mediaId = mediaId; return this; }
        public Builder tourId(UUID tourId) { this.tourId = tourId; return this; }
        public Builder uploaderAccountId(UUID uploaderAccountId) { this.uploaderAccountId = uploaderAccountId; return this; }
        public Builder mediaType(String mediaType) { this.mediaType = mediaType; return this; }
        public Builder status(String status) { this.status = status; return this; }
        public Builder faceProcessingStatus(String faceProcessingStatus) { this.faceProcessingStatus = faceProcessingStatus; return this; }
        public Builder detectedFaceCount(Integer detectedFaceCount) { this.detectedFaceCount = detectedFaceCount; return this; }
        public Builder moderationDecision(String moderationDecision) { this.moderationDecision = moderationDecision; return this; }
        public Builder rejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; return this; }

        public MediaEventPayload build() {
            return new MediaEventPayload(mediaId, tourId, uploaderAccountId, mediaType, status,
                    faceProcessingStatus, detectedFaceCount, moderationDecision, rejectionReason);
        }
    }
}

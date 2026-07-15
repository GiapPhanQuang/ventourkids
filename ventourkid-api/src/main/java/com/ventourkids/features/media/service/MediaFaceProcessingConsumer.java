package com.ventourkids.features.media.service;

import com.ventourkids.features.media.event.MediaEventPayload;
import com.ventourkids.integration.kafka.DomainEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "ventourkids.kafka.enabled", havingValue = "true")
public class MediaFaceProcessingConsumer {
    private final TourMediaService tourMediaService;

    public MediaFaceProcessingConsumer(TourMediaService tourMediaService) {
        this.tourMediaService = tourMediaService;
    }

    @KafkaListener(
            topics = "${ventourkids.kafka.topics.media-events:media.events}",
            groupId = "${ventourkids.kafka.consumer-groups.media-face-processing:media-face-processing-worker}")
    public void handleMediaEvent(DomainEvent event) {
        if (!"MEDIA_UPLOADED".equals(event.eventType())) {
            return;
        }
        UUID mediaId = extractMediaId(event.payload());
        if (mediaId != null) {
            tourMediaService.processUploadedMediaFaces(mediaId);
        }
    }

    private UUID extractMediaId(Object payload) {
        if (payload instanceof MediaEventPayload mediaPayload) {
            return mediaPayload.mediaId();
        }
        if (payload instanceof Map<?, ?> map) {
            Object value = map.get("mediaId");
            if (value == null) {
                return null;
            }
            if (value instanceof UUID uuid) {
                return uuid;
            }
            return UUID.fromString(value.toString());
        }
        return null;
    }
}

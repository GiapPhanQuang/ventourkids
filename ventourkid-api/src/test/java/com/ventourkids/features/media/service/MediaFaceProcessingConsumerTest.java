package com.ventourkids.features.media.service;

import com.ventourkids.features.media.event.MediaEventPayload;
import com.ventourkids.integration.kafka.DomainEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class MediaFaceProcessingConsumerTest {

    @Test
    void uploadedEventWithTypedPayloadTriggersFaceProcessing() {
        TourMediaService tourMediaService = mock(TourMediaService.class);
        MediaFaceProcessingConsumer consumer = new MediaFaceProcessingConsumer(tourMediaService);
        UUID mediaId = UUID.randomUUID();
        DomainEvent event = new DomainEvent(
                UUID.randomUUID().toString(),
                "MEDIA_UPLOADED",
                "media",
                Instant.parse("2026-08-02T01:00:00Z"),
                MediaEventPayload.builder().mediaId(mediaId).build());

        consumer.handleMediaEvent(event);

        verify(tourMediaService).processUploadedMediaFaces(mediaId);
    }

    @Test
    void uploadedEventWithMapPayloadTriggersFaceProcessing() {
        TourMediaService tourMediaService = mock(TourMediaService.class);
        MediaFaceProcessingConsumer consumer = new MediaFaceProcessingConsumer(tourMediaService);
        UUID mediaId = UUID.randomUUID();
        DomainEvent event = new DomainEvent(
                UUID.randomUUID().toString(),
                "MEDIA_UPLOADED",
                "media",
                Instant.parse("2026-08-02T01:00:00Z"),
                Map.of("mediaId", mediaId.toString()));

        consumer.handleMediaEvent(event);

        verify(tourMediaService).processUploadedMediaFaces(mediaId);
    }

    @Test
    void nonUploadedEventOrMissingMediaIdDoesNotTriggerFaceProcessing() {
        TourMediaService tourMediaService = mock(TourMediaService.class);
        MediaFaceProcessingConsumer consumer = new MediaFaceProcessingConsumer(tourMediaService);

        consumer.handleMediaEvent(new DomainEvent(
                UUID.randomUUID().toString(),
                "MEDIA_APPROVED",
                "media",
                Instant.parse("2026-08-02T01:00:00Z"),
                Map.of("mediaId", UUID.randomUUID().toString())));
        consumer.handleMediaEvent(new DomainEvent(
                UUID.randomUUID().toString(),
                "MEDIA_UPLOADED",
                "media",
                Instant.parse("2026-08-02T01:00:00Z"),
                Map.of()));

        verify(tourMediaService, never()).processUploadedMediaFaces(org.mockito.ArgumentMatchers.any());
    }
}

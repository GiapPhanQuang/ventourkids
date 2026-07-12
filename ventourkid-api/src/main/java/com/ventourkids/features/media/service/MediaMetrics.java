package com.ventourkids.features.media.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

/**
 * Custom Prometheus metrics for media and face recognition.
 *
 * <p>Metrics exposed:
 * <ul>
 *   <li>{@code ventourkids_media_upload_total}               – counter, tags: media_type</li>
 *   <li>{@code ventourkids_face_processing_seconds}          – timer histogram</li>
 *   <li>{@code ventourkids_face_match_total}                 – counter, tags: status (MATCHED|UNKNOWN|LOW_CONFIDENCE)</li>
 * </ul>
 */
@Component
public class MediaMetrics {

    private final MeterRegistry registry;

    public MediaMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void incrementUpload(String mediaType) {
        Counter.builder("ventourkids.media.upload")
                .description("Total media items uploaded")
                .tag("media_type", mediaType)
                .register(registry)
                .increment();
    }

    public Timer.Sample startFaceProcessingTimer() {
        return Timer.start(registry);
    }

    public void recordFaceProcessing(Timer.Sample sample, String outcome) {
        sample.stop(Timer.builder("ventourkids.face.processing")
                .description("Face recognition processing time")
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .register(registry));
    }

    public void incrementFaceMatch(String status) {
        Counter.builder("ventourkids.face.match")
                .description("Face match results by status")
                .tag("status", status)
                .register(registry)
                .increment();
    }
}

package com.ventourkids.features.retention.service;

import com.ventourkids.features.retention.entity.RetentionCategory;
import com.ventourkids.features.roster.service.RosterRetentionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * Scheduled processors for post-tour retention (BF-04 / BR-68).
 * Due plans = {@code operation_plans.status = COMPLETED} and {@code updated_at} past policy window.
 */
@Component
public class PostTourRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(PostTourRetentionJob.class);

    private final CompletedPlanRetentionQuery completedPlanRetentionQuery;
    private final FaceRetentionService faceRetentionService;
    private final MediaRetentionService mediaRetentionService;
    private final TelemetryRetentionService telemetryRetentionService;
    private final LivestreamRetentionService livestreamRetentionService;
    private final RosterRetentionService rosterRetentionService;

    public PostTourRetentionJob(
            CompletedPlanRetentionQuery completedPlanRetentionQuery,
            FaceRetentionService faceRetentionService,
            MediaRetentionService mediaRetentionService,
            TelemetryRetentionService telemetryRetentionService,
            LivestreamRetentionService livestreamRetentionService,
            RosterRetentionService rosterRetentionService) {
        this.completedPlanRetentionQuery = completedPlanRetentionQuery;
        this.faceRetentionService = faceRetentionService;
        this.mediaRetentionService = mediaRetentionService;
        this.telemetryRetentionService = telemetryRetentionService;
        this.livestreamRetentionService = livestreamRetentionService;
        this.rosterRetentionService = rosterRetentionService;
    }

    /** Face enrollment: hourly (24h window after COMPLETED). */
    @Scheduled(cron = "${ventourkids.retention.face-cron:0 15 * * * *}")
    public void processFaceRetention() {
        processCategory(RetentionCategory.FACE_ENROLLMENT, faceRetentionService::purgeByOperationPlan);
    }

    /** Media / telemetry / livestream: daily 03:00. */
    @Scheduled(cron = "${ventourkids.retention.media-cron:0 0 3 * * *}")
    public void processMediaTelemetryLivestream() {
        processCategory(RetentionCategory.MEDIA, mediaRetentionService::purgeByOperationPlan);
        processCategory(RetentionCategory.LOCATION_TELEMETRY, telemetryRetentionService::purgeByOperationPlan);
        processCategory(RetentionCategory.LIVESTREAM_RECORDINGS, livestreamRetentionService::purgeByOperationPlan);
        int livestreamGlobal = livestreamRetentionService.purgeGloballyExpired(Instant.now());
        if (livestreamGlobal > 0) {
            log.info("Livestream global retention purged {} recordings", livestreamGlobal);
        }
    }

    /** Roster PII anonymization (existing RosterRetentionService). */
    @Scheduled(cron = "${ventourkids.retention.roster-cron:0 30 3 * * *}")
    @Transactional
    public void processRosterRetention() {
        int anonymized = rosterRetentionService.anonymizeExpiredRosters(Instant.now());
        if (anonymized > 0) {
            log.info("Roster retention anonymized {} rows", anonymized);
        }
    }

    private void processCategory(RetentionCategory category, ToIntFunction<UUID> purge) {
        Instant now = Instant.now();
        List<UUID> duePlanIds = completedPlanRetentionQuery.findDuePlanIds(category, now);
        if (duePlanIds.isEmpty()) {
            return;
        }
        log.info("Processing {} COMPLETED plans for {} retention", duePlanIds.size(), category);
        for (UUID planId : duePlanIds) {
            try {
                purge.applyAsInt(planId);
            } catch (RuntimeException exception) {
                log.error("Retention purge failed for plan {} category {}: {}",
                        planId, category, exception.getMessage(), exception);
            }
        }
    }
}

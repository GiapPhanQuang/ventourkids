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
        runFaceRetention();
    }

    /** Media / telemetry / livestream: daily 03:00. */
    @Scheduled(cron = "${ventourkids.retention.media-cron:0 0 3 * * *}")
    public void processMediaTelemetryLivestream() {
        runMediaTelemetryLivestream();
    }

    /** Roster PII anonymization (existing RosterRetentionService). */
    @Scheduled(cron = "${ventourkids.retention.roster-cron:0 30 3 * * *}")
    @Transactional
    public void processRosterRetention() {
        runRosterRetention();
    }

    /** Manual / scheduled entry: face enrollment purge. */
    public CategoryRunResult runFaceRetention() {
        return processCategory(RetentionCategory.FACE_ENROLLMENT, faceRetentionService::purgeByOperationPlan);
    }

    /** Force face purge for one COMPLETED plan (dev tools; ignores retention window). */
    public CategoryRunResult runFaceRetentionForPlan(UUID operationPlanId) {
        return purgeOne(operationPlanId, faceRetentionService::purgeByOperationPlan);
    }

    /** Manual / scheduled entry: media, telemetry, livestream. */
    public CategoryRunResult runMediaTelemetryLivestream() {
        CategoryRunResult media = processCategory(RetentionCategory.MEDIA, mediaRetentionService::purgeByOperationPlan);
        CategoryRunResult telemetry = processCategory(
                RetentionCategory.LOCATION_TELEMETRY, telemetryRetentionService::purgeByOperationPlan);
        CategoryRunResult livestream = processCategory(
                RetentionCategory.LIVESTREAM_RECORDINGS, livestreamRetentionService::purgeByOperationPlan);
        int livestreamGlobal = livestreamRetentionService.purgeGloballyExpired(Instant.now());
        if (livestreamGlobal > 0) {
            log.info("Livestream global retention purged {} recordings", livestreamGlobal);
        }
        int due = media.duePlanCount() + telemetry.duePlanCount() + livestream.duePlanCount();
        int processed = media.processedCount() + telemetry.processedCount() + livestream.processedCount() + livestreamGlobal;
        return new CategoryRunResult(due, processed);
    }

    /** Force media/telemetry/livestream purge for one plan (dev tools). */
    public CategoryRunResult runMediaTelemetryLivestreamForPlan(UUID operationPlanId) {
        int processed = 0;
        processed += Math.max(0, mediaRetentionService.purgeByOperationPlan(operationPlanId));
        processed += Math.max(0, telemetryRetentionService.purgeByOperationPlan(operationPlanId));
        processed += Math.max(0, livestreamRetentionService.purgeByOperationPlan(operationPlanId));
        return new CategoryRunResult(1, processed);
    }

    /** Manual / scheduled entry: roster anonymize. */
    @Transactional
    public CategoryRunResult runRosterRetention() {
        int anonymized = rosterRetentionService.anonymizeExpiredRosters(Instant.now());
        if (anonymized > 0) {
            log.info("Roster retention anonymized {} rows", anonymized);
        }
        return new CategoryRunResult(anonymized, anonymized);
    }

    /** Force roster anonymize for one plan (dev tools; ignores retention_expires_at). */
    @Transactional
    public CategoryRunResult runRosterRetentionForPlan(UUID operationPlanId) {
        int anonymized = rosterRetentionService.anonymizeForOperationPlan(operationPlanId, Instant.now());
        return new CategoryRunResult(1, anonymized);
    }

    private CategoryRunResult purgeOne(UUID operationPlanId, ToIntFunction<UUID> purge) {
        try {
            int processed = Math.max(0, purge.applyAsInt(operationPlanId));
            return new CategoryRunResult(1, processed);
        } catch (RuntimeException exception) {
            log.error("Retention purge failed for plan {}: {}", operationPlanId, exception.getMessage(), exception);
            throw exception;
        }
    }

    private CategoryRunResult processCategory(RetentionCategory category, ToIntFunction<UUID> purge) {
        Instant now = Instant.now();
        List<UUID> duePlanIds = completedPlanRetentionQuery.findDuePlanIds(category, now);
        if (duePlanIds.isEmpty()) {
            return CategoryRunResult.empty();
        }
        log.info("Processing {} COMPLETED plans for {} retention", duePlanIds.size(), category);
        int processed = 0;
        for (UUID planId : duePlanIds) {
            try {
                processed += Math.max(0, purge.applyAsInt(planId));
            } catch (RuntimeException exception) {
                log.error("Retention purge failed for plan {} category {}: {}",
                        planId, category, exception.getMessage(), exception);
            }
        }
        return new CategoryRunResult(duePlanIds.size(), processed);
    }

    public record CategoryRunResult(int duePlanCount, int processedCount) {
        public static CategoryRunResult empty() {
            return new CategoryRunResult(0, 0);
        }
    }
}

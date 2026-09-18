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
    private final RosterRetentionService rosterRetentionService;

    public PostTourRetentionJob(
            CompletedPlanRetentionQuery completedPlanRetentionQuery,
            FaceRetentionService faceRetentionService,
            MediaRetentionService mediaRetentionService,
            TelemetryRetentionService telemetryRetentionService,
            RosterRetentionService rosterRetentionService) {
        this.completedPlanRetentionQuery = completedPlanRetentionQuery;
        this.faceRetentionService = faceRetentionService;
        this.mediaRetentionService = mediaRetentionService;
        this.telemetryRetentionService = telemetryRetentionService;
        this.rosterRetentionService = rosterRetentionService;
    }

    /** Face enrollment: hourly (24h window after COMPLETED). */
    @Scheduled(cron = "${ventourkids.retention.face-cron:0 15 * * * *}")
    public void processFaceRetention() {
        runFaceRetention();
    }

    /** Media / telemetry: daily 03:00. */
    @Scheduled(cron = "${ventourkids.retention.media-cron:0 0 3 * * *}")
    public void processMediaTelemetry() {
        runMediaTelemetry();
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

    /** Manual / scheduled entry: media and telemetry. */
    public CategoryRunResult runMediaTelemetry() {
        CategoryRunResult media = processCategory(RetentionCategory.MEDIA, mediaRetentionService::purgeByOperationPlan);
        CategoryRunResult telemetry = processCategory(
                RetentionCategory.LOCATION_TELEMETRY, telemetryRetentionService::purgeByOperationPlan);
        int due = media.duePlanCount() + telemetry.duePlanCount();
        int processed = media.processedCount() + telemetry.processedCount();
        return new CategoryRunResult(due, processed);
    }

    /** Force media/telemetry purge for one plan (dev tools). */
    public CategoryRunResult runMediaTelemetryForPlan(UUID operationPlanId) {
        int processed = 0;
        processed += Math.max(0, mediaRetentionService.purgeByOperationPlan(operationPlanId));
        processed += Math.max(0, telemetryRetentionService.purgeByOperationPlan(operationPlanId));
        return new CategoryRunResult(1, processed);
    }

    /** @deprecated use {@link #runMediaTelemetry()} */
    @Deprecated
    public CategoryRunResult runMediaTelemetryLivestream() {
        return runMediaTelemetry();
    }

    /** @deprecated use {@link #runMediaTelemetryForPlan(UUID)} */
    @Deprecated
    public CategoryRunResult runMediaTelemetryLivestreamForPlan(UUID operationPlanId) {
        return runMediaTelemetryForPlan(operationPlanId);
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

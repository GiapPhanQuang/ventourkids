package com.ventourkids.management.admin.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.parent.service.InvitationExpiryJob;
import com.ventourkids.features.retention.service.PostTourRetentionJob;
import com.ventourkids.management.admin.dto.CompletedPlanOptionResponse;
import com.ventourkids.management.admin.dto.ManualJobCatalogResponse;
import com.ventourkids.management.admin.dto.ManualJobRunHandleResponse;
import com.ventourkids.management.admin.dto.ManualJobRunResponse;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.admin.repository.DevManualJobJdbcRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Service
public class DevManualJobService {

    public static final String JOB_FACE = "FACE_RETENTION";
    public static final String JOB_MEDIA = "MEDIA_TELEMETRY_LIVESTREAM";
    public static final String JOB_ROSTER = "ROSTER_ANONYMIZE";
    public static final String JOB_EXPIRE = "EXPIRE_LINKS";
    public static final String JOB_ALL = "RUN_ALL";

    private static final Logger log = LoggerFactory.getLogger(DevManualJobService.class);
    private static final Set<String> SINGLE_JOB_KEYS = Set.of(JOB_FACE, JOB_MEDIA, JOB_ROSTER, JOB_EXPIRE);

    private final DeveloperModeService developerModeService;
    private final PostTourRetentionJob postTourRetentionJob;
    private final InvitationExpiryJob invitationExpiryJob;
    private final AuditEventService auditEventService;
    private final OperationPlanRepository operationPlanRepository;
    private final DevManualJobJdbcRepository devManualJobJdbcRepository;
    private final Executor devManualJobExecutor;
    private final ConcurrentHashMap<UUID, ManualJobRunHandleResponse> runs = new ConcurrentHashMap<>();

    public DevManualJobService(
            DeveloperModeService developerModeService,
            PostTourRetentionJob postTourRetentionJob,
            InvitationExpiryJob invitationExpiryJob,
            AuditEventService auditEventService,
            OperationPlanRepository operationPlanRepository,
            DevManualJobJdbcRepository devManualJobJdbcRepository,
            @Qualifier("devManualJobExecutor") Executor devManualJobExecutor) {
        this.developerModeService = developerModeService;
        this.postTourRetentionJob = postTourRetentionJob;
        this.invitationExpiryJob = invitationExpiryJob;
        this.auditEventService = auditEventService;
        this.operationPlanRepository = operationPlanRepository;
        this.devManualJobJdbcRepository = devManualJobJdbcRepository;
        this.devManualJobExecutor = devManualJobExecutor;
    }

    public ManualJobCatalogResponse catalog() {
        return new ManualJobCatalogResponse(
                developerModeService.isEnabled(),
                List.of(
                        new ManualJobCatalogResponse.ManualJobDescriptor(
                                JOB_FACE,
                                "Lưu trữ khuôn mặt",
                                "Xóa dữ liệu khuôn mặt. Có chọn tour: ép chạy tour đó; không chọn: chỉ plan đã đến hạn."),
                        new ManualJobCatalogResponse.ManualJobDescriptor(
                                JOB_MEDIA,
                                "Media / GPS",
                                "Xóa media và GPS. Có chọn tour: ép chạy tour đó; không chọn: chỉ plan đến hạn."),
                        new ManualJobCatalogResponse.ManualJobDescriptor(
                                JOB_ROSTER,
                                "Ẩn danh danh sách học sinh",
                                "Ẩn danh roster. Có chọn tour: ép ẩn danh tour đó; không chọn: theo retention_expires_at."),
                        new ManualJobCatalogResponse.ManualJobDescriptor(
                                JOB_EXPIRE,
                                "Hết hạn lời mời & liên kết chuyến",
                                "Có chọn tour: hết hạn liên kết TRIP của tour đó; không chọn: hết hạn toàn hệ thống theo expires_at."),
                        new ManualJobCatalogResponse.ManualJobDescriptor(
                                JOB_ALL,
                                "Chạy tất cả",
                                "Chạy lần lượt khuôn mặt, media, roster và hết hạn (theo tour đã chọn nếu có).")));
    }

    public List<CompletedPlanOptionResponse> listCompletedPlans() {
        developerModeService.requireEnabled();
        return devManualJobJdbcRepository.listCompletedPlans();
    }

    public ManualJobRunHandleResponse start(UUID actorId, String jobKey, UUID operationPlanId) {
        developerModeService.requireEnabled();
        if (operationPlanId != null) {
            requireCompletedPlan(operationPlanId);
        }
        String key = normalizeJobKey(jobKey);
        if (!SINGLE_JOB_KEYS.contains(key)) {
            throw new AppException(
                    "DEV_JOB_UNKNOWN",
                    "Không nhận diện được tác vụ: " + jobKey,
                    HttpStatus.BAD_REQUEST);
        }
        return enqueue(actorId, key, operationPlanId, false);
    }

    public ManualJobRunHandleResponse startAll(UUID actorId, UUID operationPlanId) {
        developerModeService.requireEnabled();
        if (operationPlanId != null) {
            requireCompletedPlan(operationPlanId);
        }
        return enqueue(actorId, JOB_ALL, operationPlanId, true);
    }

    public ManualJobRunHandleResponse getRun(UUID runId) {
        developerModeService.requireEnabled();
        ManualJobRunHandleResponse found = runs.get(runId);
        if (found == null) {
            throw new AppException(
                    "DEV_JOB_RUN_NOT_FOUND",
                    "Không tìm thấy lần chạy tác vụ",
                    HttpStatus.NOT_FOUND);
        }
        return found;
    }

    private ManualJobRunHandleResponse enqueue(
            UUID actorId, String jobKey, UUID operationPlanId, boolean runAll) {
        UUID runId = UUID.randomUUID();
        ManualJobRunHandleResponse started = new ManualJobRunHandleResponse(
                runId,
                jobKey,
                ManualJobRunHandleResponse.STARTED,
                operationPlanId,
                List.of(),
                "Đã xếp hàng tác vụ. Đang chạy nền.");
        runs.put(runId, started);
        try {
            devManualJobExecutor.execute(() -> executeQueued(runId, actorId, jobKey, operationPlanId, runAll));
        } catch (RejectedExecutionException exception) {
            runs.remove(runId);
            throw new AppException(
                    "DEV_JOB_BUSY",
                    "Hệ thống đang bận chạy tác vụ khác. Vui lòng thử lại.",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        return started;
    }

    private void executeQueued(
            UUID runId, UUID actorId, String jobKey, UUID operationPlanId, boolean runAll) {
        try {
            List<ManualJobRunResponse> jobs = runAll
                    ? runAllJobs(actorId, operationPlanId)
                    : List.of(run(actorId, jobKey, operationPlanId));
            String message = runAll
                    ? (operationPlanId == null
                            ? "Đã chạy tất cả tác vụ"
                            : "Đã chạy tất cả tác vụ cho tour đã chọn")
                    : jobs.get(0).message();
            runs.put(runId, new ManualJobRunHandleResponse(
                    runId,
                    jobKey,
                    ManualJobRunHandleResponse.SUCCEEDED,
                    operationPlanId,
                    jobs,
                    message));
        } catch (RuntimeException exception) {
            String message = exception instanceof AppException appException
                    ? appException.getMessage()
                    : "Tác vụ thất bại: " + exception.getMessage();
            log.error("Dev manual job {} failed: {}", jobKey, exception.getMessage(), exception);
            runs.put(runId, new ManualJobRunHandleResponse(
                    runId,
                    jobKey,
                    ManualJobRunHandleResponse.FAILED,
                    operationPlanId,
                    List.of(),
                    message));
        }
    }

    public ManualJobRunResponse run(UUID actorId, String jobKey, UUID operationPlanId) {
        developerModeService.requireEnabled();
        if (operationPlanId != null) {
            requireCompletedPlan(operationPlanId);
        }
        String key = normalizeJobKey(jobKey);
        long started = System.currentTimeMillis();
        ManualJobRunResponse response = switch (key) {
            case JOB_FACE -> fromCategory(
                    JOB_FACE,
                    operationPlanId == null
                            ? postTourRetentionJob.runFaceRetention()
                            : postTourRetentionJob.runFaceRetentionForPlan(operationPlanId),
                    operationPlanId == null
                            ? "Đã chạy lưu trữ khuôn mặt (các plan đến hạn)"
                            : "Đã ép chạy lưu trữ khuôn mặt cho tour đã chọn");
            case JOB_MEDIA -> fromCategory(
                    JOB_MEDIA,
                    operationPlanId == null
                            ? postTourRetentionJob.runMediaTelemetry()
                            : postTourRetentionJob.runMediaTelemetryForPlan(operationPlanId),
                    operationPlanId == null
                            ? "Đã chạy lưu trữ media / GPS (các plan đến hạn)"
                            : "Đã ép chạy lưu trữ media / GPS cho tour đã chọn");
            case JOB_ROSTER -> fromCategory(
                    JOB_ROSTER,
                    operationPlanId == null
                            ? postTourRetentionJob.runRosterRetention()
                            : postTourRetentionJob.runRosterRetentionForPlan(operationPlanId),
                    operationPlanId == null
                            ? "Đã chạy ẩn danh danh sách học sinh (đã đến hạn)"
                            : "Đã ép ẩn danh roster cho tour đã chọn");
            case JOB_EXPIRE -> fromExpiry(
                    operationPlanId == null
                            ? invitationExpiryJob.expireOverdueWithStats()
                            : invitationExpiryJob.expireTripLinksForPlan(operationPlanId),
                    operationPlanId != null);
            default -> throw new AppException(
                    "DEV_JOB_UNKNOWN",
                    "Không nhận diện được tác vụ: " + jobKey,
                    HttpStatus.BAD_REQUEST);
        };
        long elapsed = System.currentTimeMillis() - started;
        ManualJobRunResponse withElapsed = new ManualJobRunResponse(
                response.jobKey(),
                response.duePlanCount(),
                response.processedCount(),
                elapsed,
                response.message());

        Map<String, Object> payload = new HashMap<>();
        payload.put("jobKey", withElapsed.jobKey());
        payload.put("duePlanCount", withElapsed.duePlanCount());
        payload.put("processedCount", withElapsed.processedCount());
        payload.put("elapsedMs", withElapsed.elapsedMs());
        if (operationPlanId != null) {
            payload.put("operationPlanId", operationPlanId.toString());
        }
        auditEventService.write(
                "SYSTEM",
                "DEV_MANUAL_JOB_RUN",
                actorId,
                operationPlanId != null ? operationPlanId : actorId,
                operationPlanId != null ? "OPERATION_PLAN" : "DEV_JOB",
                withElapsed.jobKey(),
                payload);
        return withElapsed;
    }

    public List<ManualJobRunResponse> runAllJobs(UUID actorId, UUID operationPlanId) {
        developerModeService.requireEnabled();
        List<ManualJobRunResponse> results = new ArrayList<>();
        for (String key : List.of(JOB_FACE, JOB_MEDIA, JOB_ROSTER, JOB_EXPIRE)) {
            results.add(run(actorId, key, operationPlanId));
        }
        return results;
    }

    private String normalizeJobKey(String jobKey) {
        return jobKey == null ? "" : jobKey.trim().toUpperCase(Locale.ROOT);
    }

    private void requireCompletedPlan(UUID operationPlanId) {
        OperationPlan plan = operationPlanRepository.findById(operationPlanId)
                .orElseThrow(() -> new AppException(
                        "DEV_PLAN_NOT_FOUND",
                        "Không tìm thấy kế hoạch vận hành",
                        HttpStatus.NOT_FOUND));
        if (plan.getStatus() != OperationPlanStatus.COMPLETED) {
            throw new AppException(
                    "DEV_PLAN_NOT_COMPLETED",
                    "Chỉ được chọn kế hoạch ở trạng thái COMPLETED",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private ManualJobRunResponse fromCategory(
            String jobKey,
            PostTourRetentionJob.CategoryRunResult result,
            String message) {
        return new ManualJobRunResponse(
                jobKey,
                result.duePlanCount(),
                result.processedCount(),
                0L,
                message + " (kế hoạch=" + result.duePlanCount()
                        + ", đã xử lý=" + result.processedCount() + ")");
    }

    private ManualJobRunResponse fromExpiry(InvitationExpiryJob.ExpiryRunResult result, boolean scopedToPlan) {
        return new ManualJobRunResponse(
                JOB_EXPIRE,
                result.total(),
                result.total(),
                0L,
                (scopedToPlan
                        ? "Đã hết hạn liên kết chuyến của tour đã chọn: "
                        : "Đã hết hạn: lời mời=" + result.invitations()
                        + ", quyền hiện trường=" + result.fieldGrants()
                        + ", liên kết chuyến=")
                        + (scopedToPlan ? result.tripLinks() : result.tripLinks()));
    }
}

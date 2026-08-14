package com.ventourkids.management.admin.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.parent.service.InvitationExpiryJob;
import com.ventourkids.features.retention.service.PostTourRetentionJob;
import com.ventourkids.management.admin.dto.CompletedPlanOptionResponse;
import com.ventourkids.management.admin.dto.ManualJobCatalogResponse;
import com.ventourkids.management.admin.dto.ManualJobRunResponse;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class DevManualJobService {

    public static final String JOB_FACE = "FACE_RETENTION";
    public static final String JOB_MEDIA = "MEDIA_TELEMETRY_LIVESTREAM";
    public static final String JOB_ROSTER = "ROSTER_ANONYMIZE";
    public static final String JOB_EXPIRE = "EXPIRE_LINKS";
    public static final String JOB_ALL = "RUN_ALL";

    private final DeveloperModeService developerModeService;
    private final PostTourRetentionJob postTourRetentionJob;
    private final InvitationExpiryJob invitationExpiryJob;
    private final AuditEventService auditEventService;
    private final OperationPlanRepository operationPlanRepository;
    private final JdbcTemplate jdbcTemplate;

    public DevManualJobService(
            DeveloperModeService developerModeService,
            PostTourRetentionJob postTourRetentionJob,
            InvitationExpiryJob invitationExpiryJob,
            AuditEventService auditEventService,
            OperationPlanRepository operationPlanRepository,
            JdbcTemplate jdbcTemplate) {
        this.developerModeService = developerModeService;
        this.postTourRetentionJob = postTourRetentionJob;
        this.invitationExpiryJob = invitationExpiryJob;
        this.auditEventService = auditEventService;
        this.operationPlanRepository = operationPlanRepository;
        this.jdbcTemplate = jdbcTemplate;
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
                                "Media / GPS / livestream",
                                "Xóa media, GPS, livestream. Có chọn tour: ép chạy tour đó; không chọn: chỉ plan đến hạn."),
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
        return jdbcTemplate.query("""
                SELECT op.id AS operation_plan_id,
                       b.id AS booking_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       COALESCE(sch.name, '') AS school_name,
                       op.planned_date,
                       op.updated_at AS completed_at
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN schools sch ON sch.id = b.school_id
                WHERE op.status = 'COMPLETED'
                ORDER BY op.updated_at DESC NULLS LAST
                LIMIT 100
                """,
                (rs, rowNum) -> new CompletedPlanOptionResponse(
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("tour_name"),
                        rs.getString("school_name"),
                        rs.getDate("planned_date") == null ? null : rs.getDate("planned_date").toLocalDate(),
                        rs.getTimestamp("completed_at") == null ? null : rs.getTimestamp("completed_at").toInstant()));
    }

    public ManualJobRunResponse run(UUID actorId, String jobKey, UUID operationPlanId) {
        developerModeService.requireEnabled();
        if (operationPlanId != null) {
            requireCompletedPlan(operationPlanId);
        }
        String key = jobKey == null ? "" : jobKey.trim().toUpperCase(Locale.ROOT);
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
                            ? postTourRetentionJob.runMediaTelemetryLivestream()
                            : postTourRetentionJob.runMediaTelemetryLivestreamForPlan(operationPlanId),
                    operationPlanId == null
                            ? "Đã chạy lưu trữ media / GPS / livestream (các plan đến hạn)"
                            : "Đã ép chạy lưu trữ media / GPS / livestream cho tour đã chọn");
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

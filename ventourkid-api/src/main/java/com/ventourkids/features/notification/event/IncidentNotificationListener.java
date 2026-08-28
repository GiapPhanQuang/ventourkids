package com.ventourkids.features.notification.event;

import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.event.IncidentCreatedEvent;
import com.ventourkids.features.incident.event.MissingStudentEscalatedEvent;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class IncidentNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(IncidentNotificationListener.class);

    private final NotificationService notificationService;
    private final ParentNotificationRecipientResolver parentRecipientResolver;
    private final NotificationRecipientResolver recipientResolver;
    private final GuideNotificationRecipientResolver guideRecipientResolver;
    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final IncidentReportRepository incidentReportRepository;
    private final JdbcTemplate jdbcTemplate;

    public IncidentNotificationListener(
            NotificationService notificationService,
            ParentNotificationRecipientResolver parentRecipientResolver,
            NotificationRecipientResolver recipientResolver,
            GuideNotificationRecipientResolver guideRecipientResolver,
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            IncidentReportRepository incidentReportRepository,
            JdbcTemplate jdbcTemplate) {
        this.notificationService = notificationService;
        this.parentRecipientResolver = parentRecipientResolver;
        this.recipientResolver = recipientResolver;
        this.guideRecipientResolver = guideRecipientResolver;
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.incidentReportRepository = incidentReportRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onIncidentCreated(IncidentCreatedEvent event) {
        UUID operationPlanId = resolveOperationPlanId(event.tourInstanceId(), event.tourId());
        String title = buildIncidentTitle(event.incidentType(), event.severity());
        String body = StringUtils.hasText(event.title())
                ? event.title().trim()
                : "Có báo cáo sự cố mới. Vui lòng mở ứng dụng để xem chi tiết.";

        Set<UUID> staffRecipients = new LinkedHashSet<>();
        staffRecipients.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(
                Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        staffRecipients.addAll(guideRecipientResolver.findAssignedGuideAccountIds(operationPlanId));
        if (!staffRecipients.isEmpty()) {
            notificationService.createInApp(
                    NotificationType.INCIDENT_ALERT,
                    mapPriority(event.severity()),
                    NotificationCategory.SAFETY,
                    title,
                    body,
                    event.incidentId(),
                    "INCIDENT",
                    incidentPayload(event.incidentId(), operationPlanId, null),
                    "incident.created.staff",
                    staffRecipients);
            lifecycleEmailDispatcher.send(
                    staffRecipients,
                    null,
                    title + " – VentourKids",
                    title,
                    body + " Vui lòng mở VentourKids để xem chi tiết.");
        }

        if (event.affectedStudentIds() == null || event.affectedStudentIds().isEmpty()) {
            return;
        }
        Set<UUID> parentRecipients = new LinkedHashSet<>(
                parentRecipientResolver.findParentAccountIdsForRosterStudents(
                        operationPlanId, event.affectedStudentIds()));
        if (parentRecipients.isEmpty()) {
            log.debug("[IncidentNotification] No parent recipients for incident {}", event.incidentId());
            return;
        }

        notificationService.createInApp(
                NotificationType.INCIDENT_ALERT,
                mapPriority(event.severity()),
                NotificationCategory.SAFETY,
                title,
                body,
                event.incidentId(),
                "INCIDENT",
                incidentPayload(event.incidentId(), operationPlanId, null),
                "incident.created",
                parentRecipients);
        lifecycleEmailDispatcher.send(
                parentRecipients,
                null,
                title + " – VentourKids",
                title,
                body + " Vui lòng mở app VentourKids để xem cập nhật.");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMissingStudentEscalated(MissingStudentEscalatedEvent event) {
        UUID operationPlanId = incidentReportRepository.findById(event.incidentId())
                .map(report -> report.getTourInstanceId() != null
                        ? report.getTourInstanceId()
                        : report.getTourId())
                .orElse(event.tourId());

        Set<UUID> parentRecipients = new LinkedHashSet<>(
                parentRecipientResolver.findParentAccountIdsForRosterStudents(
                        operationPlanId, List.of(event.missingStudentId())));
        if (!parentRecipients.isEmpty()) {
            notificationService.createInApp(
                    NotificationType.MISSING_STUDENT,
                    NotificationPriority.CRITICAL,
                    NotificationCategory.SAFETY,
                    "Cảnh báo mất liên lạc học sinh",
                    "Đoàn đang xác minh thông tin. Vui lòng chờ cập nhật.",
                    event.incidentId(),
                    "INCIDENT",
                    incidentPayload(event.incidentId(), operationPlanId, event.missingStudentId()),
                    "incident.missing_student",
                    parentRecipients);
            lifecycleEmailDispatcher.send(
                    parentRecipients,
                    null,
                    "Cảnh báo mất liên lạc học sinh – VentourKids",
                    "Cảnh báo mất liên lạc học sinh",
                    "Đoàn đang xác minh thông tin. Vui lòng chờ cập nhật trên app VentourKids.");
        }

        Set<UUID> staffRecipients = new LinkedHashSet<>();
        staffRecipients.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(
                Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        staffRecipients.addAll(guideRecipientResolver.findAssignedGuideAccountIds(operationPlanId));
        staffRecipients.addAll(findActiveFieldAdultAccountIds(operationPlanId));
        if (!staffRecipients.isEmpty()) {
            String staffBody = "Một học sinh được báo mất liên lạc. Bên vận hành gọi ngay số trường / GV đoàn trên hồ sơ tour — "
                    + "leo thang 30 phút trên app không thay cây điện thoại.";
            notificationService.createInApp(
                    NotificationType.MISSING_STUDENT,
                    NotificationPriority.CRITICAL,
                    NotificationCategory.SAFETY,
                    "Khẩn cấp: mất liên lạc học sinh",
                    staffBody,
                    event.incidentId(),
                    "INCIDENT",
                    incidentPayload(event.incidentId(), operationPlanId, event.missingStudentId()),
                    "incident.missing_student.staff",
                    staffRecipients);
            lifecycleEmailDispatcher.send(
                    staffRecipients,
                    null,
                    "Khẩn cấp: mất liên lạc học sinh – VentourKids",
                    "Khẩn cấp: mất liên lạc học sinh",
                    staffBody);
        }
    }

    private Set<UUID> findActiveFieldAdultAccountIds(UUID operationPlanId) {
        if (operationPlanId == null || jdbcTemplate == null) return Set.of();
        return new LinkedHashSet<>(jdbcTemplate.query("""
                SELECT account_id FROM trip_field_grants
                WHERE operation_plan_id = ? AND status = 'ACTIVE'
                  AND (expires_at IS NULL OR expires_at > now())
                  AND capabilities::text LIKE '%INCIDENT_REPORT%'
                """, (rs, row) -> rs.getObject(1, UUID.class), operationPlanId));
    }

    private static Map<String, Object> incidentPayload(UUID incidentId, UUID operationPlanId, UUID rosterStudentId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("actionPath", "/tour-manager/incidents?incidentId=" + incidentId);
        payload.put("mobileActionPath", "/incident/" + incidentId);
        payload.put("incidentId", incidentId.toString());
        if (operationPlanId != null) {
            payload.put("tourId", operationPlanId.toString());
            payload.put("operationPlanId", operationPlanId.toString());
        }
        if (rosterStudentId != null) {
            payload.put("missingStudentId", rosterStudentId.toString());
        }
        return payload;
    }

    private static UUID resolveOperationPlanId(UUID tourInstanceId, UUID tourId) {
        return tourInstanceId != null ? tourInstanceId : tourId;
    }

    private static NotificationPriority mapPriority(IncidentSeverity severity) {
        return switch (severity) {
            case CRITICAL -> NotificationPriority.CRITICAL;
            case HIGH -> NotificationPriority.HIGH;
            case MEDIUM -> NotificationPriority.NORMAL;
            case LOW -> NotificationPriority.LOW;
        };
    }

    private static String buildIncidentTitle(IncidentType type, IncidentSeverity severity) {
        String typeLabel = switch (type) {
            case MEDICAL -> "Sự cố y tế";
            case LOST_STUDENT -> "Mất liên lạc học sinh";
            case INJURY -> "Chấn thương";
            case BEHAVIORAL -> "Hành vi";
            case DELAY -> "Chậm trễ / vận chuyển";
            case PROPERTY_DAMAGE -> "Hư hỏng tài sản";
            case OTHER -> "Sự cố tour";
        };
        if (severity == IncidentSeverity.CRITICAL || severity == IncidentSeverity.HIGH) {
            return "Cảnh báo: " + typeLabel;
        }
        return "Thông báo: " + typeLabel;
    }
}

package com.ventourkids.features.notification.event;

import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.event.IncidentCreatedEvent;
import com.ventourkids.features.incident.event.MissingStudentEscalatedEvent;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class IncidentNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(IncidentNotificationListener.class);

    private final NotificationService notificationService;
    private final ParentNotificationRecipientResolver recipientResolver;
    private final IncidentReportRepository incidentReportRepository;

    public IncidentNotificationListener(
            NotificationService notificationService,
            ParentNotificationRecipientResolver recipientResolver,
            IncidentReportRepository incidentReportRepository) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.incidentReportRepository = incidentReportRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onIncidentCreated(IncidentCreatedEvent event) {
        if (event.affectedStudentIds() == null || event.affectedStudentIds().isEmpty()) {
            return;
        }
        UUID operationPlanId = resolveOperationPlanId(event.tourInstanceId(), event.tourId());
        Set<UUID> recipients = new LinkedHashSet<>(
                recipientResolver.findParentAccountIdsForRosterStudents(
                        operationPlanId, event.affectedStudentIds()));
        if (recipients.isEmpty()) {
            log.debug("[IncidentNotification] No parent recipients for incident {}", event.incidentId());
            return;
        }

        String title = buildIncidentTitle(event.incidentType(), event.severity());
        String body = StringUtils.hasText(event.title())
                ? event.title().trim()
                : "Tour của con bạn có báo cáo sự cố mới. Vui lòng mở ứng dụng để xem chi tiết.";

        UUID notificationId = notificationService.createInApp(
                NotificationType.INCIDENT_ALERT,
                mapPriority(event.severity()),
                NotificationCategory.SAFETY,
                title,
                body,
                event.incidentId(),
                "INCIDENT",
                Map.of(
                        "actionPath", "/notifications",
                        "incidentId", event.incidentId().toString(),
                        "tourId", operationPlanId != null ? operationPlanId.toString() : ""),
                "incident.created",
                recipients);
        log.info("[IncidentNotification] Sent incident.created in-app notification {} to {} parents",
                notificationId, recipients.size());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMissingStudentEscalated(MissingStudentEscalatedEvent event) {
        UUID operationPlanId = incidentReportRepository.findById(event.incidentId())
                .map(report -> report.getTourInstanceId() != null
                        ? report.getTourInstanceId()
                        : report.getTourId())
                .orElse(event.tourId());
        Set<UUID> recipients = new LinkedHashSet<>(
                recipientResolver.findParentAccountIdsForRosterStudents(
                        operationPlanId, List.of(event.missingStudentId())));
        if (recipients.isEmpty()) {
            log.debug("[IncidentNotification] No parent recipients for missing-student incident {}",
                    event.incidentId());
            return;
        }

        UUID notificationId = notificationService.createInApp(
                NotificationType.MISSING_STUDENT,
                NotificationPriority.CRITICAL,
                NotificationCategory.SAFETY,
                "Cảnh báo mất liên lạc học sinh",
                "Hệ thống ghi nhận báo cáo mất liên lạc học sinh trên tour. Vui lòng kiểm tra ngay.",
                event.incidentId(),
                "INCIDENT",
                Map.of(
                        "actionPath", "/notifications",
                        "incidentId", event.incidentId().toString(),
                        "missingStudentId", event.missingStudentId().toString()),
                "incident.missing_student",
                recipients);
        log.info("[IncidentNotification] Sent missing-student in-app notification {} to {} parents",
                notificationId, recipients.size());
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

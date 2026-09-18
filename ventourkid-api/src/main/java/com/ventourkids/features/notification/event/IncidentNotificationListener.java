package com.ventourkids.features.notification.event;

import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.event.IncidentCreatedEvent;
import com.ventourkids.features.incident.event.MissingStudentEscalatedEvent;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.incident.service.IncidentDisplayContextService;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
public class IncidentNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(IncidentNotificationListener.class);
    private static final int DESCRIPTION_LIMIT = 280;
    private static final int TITLE_SNIPPET_LIMIT = 80;

    private final NotificationService notificationService;
    private final ParentNotificationRecipientResolver parentRecipientResolver;
    private final NotificationRecipientResolver recipientResolver;
    private final GuideNotificationRecipientResolver guideRecipientResolver;
    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final IncidentReportRepository incidentReportRepository;
    private final IncidentDisplayContextService displayContextService;
    private final JdbcTemplate jdbcTemplate;

    public IncidentNotificationListener(
            NotificationService notificationService,
            ParentNotificationRecipientResolver parentRecipientResolver,
            NotificationRecipientResolver recipientResolver,
            GuideNotificationRecipientResolver guideRecipientResolver,
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            IncidentReportRepository incidentReportRepository,
            IncidentDisplayContextService displayContextService,
            JdbcTemplate jdbcTemplate) {
        this.notificationService = notificationService;
        this.parentRecipientResolver = parentRecipientResolver;
        this.recipientResolver = recipientResolver;
        this.guideRecipientResolver = guideRecipientResolver;
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.incidentReportRepository = incidentReportRepository;
        this.displayContextService = displayContextService;
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * AFTER_COMMIT + @Async: incident create must return 201 immediately.
     * Sync FCM/email in this listener previously blocked the HTTP thread past mobile
     * receiveTimeout (15s) → client showed "create failed" while DB + notifications already succeeded.
     */
    @Async("notificationDispatchExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onIncidentCreated(IncidentCreatedEvent event) {
        try {
            dispatchIncidentCreated(event);
        } catch (RuntimeException exception) {
            log.error("[IncidentNotification] Failed after incident {} was committed: {}",
                    event.incidentId(), exception.getMessage(), exception);
        }
    }

    private void dispatchIncidentCreated(IncidentCreatedEvent event) {
        UUID operationPlanId = resolveOperationPlanId(event.tourInstanceId(), event.tourId());
        IncidentReport report = incidentReportRepository.findById(event.incidentId()).orElse(null);
        IncidentDisplayContextService.TourDisplay tour =
                displayContextService.resolveTour(event.tourId(), operationPlanId);

        String title = buildIncidentAlertTitle(event);
        String staffBody = buildIncidentBody(event, report, tour, false);
        String parentBody = buildIncidentBody(event, report, tour, true);

        Set<UUID> staffRecipients = fieldStaffRecipients(operationPlanId, event.tourId());
        if (!staffRecipients.isEmpty()) {
            notificationService.createInApp(
                    NotificationType.INCIDENT_ALERT,
                    mapPriority(event.severity()),
                    NotificationCategory.SAFETY,
                    title,
                    staffBody,
                    event.incidentId(),
                    "INCIDENT",
                    incidentPayload(event.incidentId(), operationPlanId, event.tourId(), null),
                    "incident.created.staff",
                    staffRecipients);
            lifecycleEmailDispatcher.send(
                    staffRecipients,
                    null,
                    title + " – VentourKids",
                    title,
                    staffBody);
        }

        notifyAffectedParents(
                event.incidentId(),
                operationPlanId,
                event.affectedStudentIds(),
                null,
                NotificationType.INCIDENT_ALERT,
                mapPriority(event.severity()),
                title,
                parentBody,
                "incident.created",
                title + " – VentourKids",
                parentBody);
    }

    @Async("notificationDispatchExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMissingStudentEscalated(MissingStudentEscalatedEvent event) {
        try {
            dispatchMissingStudentEscalated(event);
        } catch (RuntimeException exception) {
            log.error("[IncidentNotification] Failed after missing-student incident {} was committed: {}",
                    event.incidentId(), exception.getMessage(), exception);
        }
    }

    private void dispatchMissingStudentEscalated(MissingStudentEscalatedEvent event) {
        UUID operationPlanId = incidentReportRepository.findById(event.incidentId())
                .map(report -> report.getTourInstanceId() != null
                        ? report.getTourInstanceId()
                        : report.getTourId())
                .orElse(event.tourId());

        IncidentDisplayContextService.TourDisplay tour =
                displayContextService.resolveTour(event.tourId(), operationPlanId);
        String tourLine = formatTourLine(tour);
        String studentName = resolveStudentNames(List.of(event.missingStudentId())).stream()
                .findFirst()
                .orElse(null);

        String parentBody = new StringBuilder()
                .append(StringUtils.hasText(tourLine) ? tourLine + "\n" : "")
                .append(StringUtils.hasText(studentName) ? "Học sinh: " + studentName + "\n" : "")
                .append("Đoàn đang xác minh thông tin học sinh mất liên lạc. Vui lòng chờ cập nhật trên app VentourKids.")
                .toString()
                .trim();
        notifyAffectedParents(
                event.incidentId(),
                operationPlanId,
                List.of(event.missingStudentId()),
                event.missingStudentId(),
                NotificationType.MISSING_STUDENT,
                NotificationPriority.CRITICAL,
                "Cảnh báo mất liên lạc học sinh",
                parentBody,
                "incident.missing_student",
                "Cảnh báo mất liên lạc học sinh – VentourKids",
                parentBody);

        Set<UUID> staffRecipients = fieldStaffRecipients(operationPlanId, event.tourId());
        staffRecipients.addAll(findActiveFieldAdultAccountIds(operationPlanId));
        if (!staffRecipients.isEmpty()) {
            String staffBody = new StringBuilder()
                    .append(StringUtils.hasText(tourLine) ? tourLine + "\n" : "")
                    .append(StringUtils.hasText(studentName) ? "Học sinh: " + studentName + "\n" : "")
                    .append("Một học sinh được báo mất liên lạc. Bên vận hành gọi ngay số trường / GV đoàn trên hồ sơ tour — ")
                    .append("leo thang 30 phút trên app không thay cây điện thoại.")
                    .toString()
                    .trim();
            notificationService.createInApp(
                    NotificationType.MISSING_STUDENT,
                    NotificationPriority.CRITICAL,
                    NotificationCategory.SAFETY,
                    "Khẩn cấp: mất liên lạc học sinh",
                    staffBody,
                    event.incidentId(),
                    "INCIDENT",
                    incidentPayload(event.incidentId(), operationPlanId, event.tourId(), event.missingStudentId()),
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

    /**
     * Parents on the tour: linked children when the report names students,
     * otherwise every ACTIVE trip-linked parent (delay / property / no-student reports).
     */
    private void notifyAffectedParents(
            UUID incidentId,
            UUID operationPlanId,
            List<UUID> affectedStudentIds,
            UUID missingStudentId,
            NotificationType type,
            NotificationPriority priority,
            String title,
            String body,
            String sourceEvent,
            String emailSubject,
            String emailBody) {
        Set<UUID> parentRecipients = resolveParentRecipients(operationPlanId, affectedStudentIds);
        if (parentRecipients.isEmpty()) {
            log.debug("[IncidentNotification] No parent recipients for incident {}", incidentId);
            return;
        }
        notificationService.createInApp(
                type,
                priority,
                NotificationCategory.SAFETY,
                title,
                body,
                incidentId,
                "INCIDENT",
                incidentPayload(incidentId, operationPlanId, null, missingStudentId),
                sourceEvent,
                parentRecipients);
        lifecycleEmailDispatcher.send(
                parentRecipients,
                null,
                emailSubject,
                title,
                emailBody);
    }

    private Set<UUID> resolveParentRecipients(UUID operationPlanId, List<UUID> affectedStudentIds) {
        if (affectedStudentIds == null || affectedStudentIds.isEmpty()) {
            return new LinkedHashSet<>(parentRecipientResolver.findParentAccountIdsForTour(operationPlanId));
        }
        return new LinkedHashSet<>(
                parentRecipientResolver.findParentAccountIdsForRosterStudents(
                        operationPlanId, affectedStudentIds));
    }

    private Set<UUID> fieldStaffRecipients(UUID operationPlanId, UUID bookingId) {
        Set<UUID> staffRecipients = new LinkedHashSet<>();
        staffRecipients.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(
                Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        staffRecipients.addAll(guideRecipientResolver.findAssignedGuideAccountIds(operationPlanId));
        staffRecipients.addAll(recipientResolver.findAccompanyingTeacherAccountIds(operationPlanId));
        staffRecipients.addAll(recipientResolver.findSchoolRepresentativeAccountIds(
                operationPlanId, bookingId));
        return staffRecipients;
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

    private static Map<String, Object> incidentPayload(
            UUID incidentId,
            UUID operationPlanId,
            UUID bookingId,
            UUID rosterStudentId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("actionPath", "/tour-manager/incidents?incidentId=" + incidentId);
        payload.put("schoolActionPath", schoolIncidentPath(operationPlanId, incidentId));
        payload.put("mobileActionPath", "/incident/" + incidentId);
        payload.put("incidentId", incidentId.toString());
        if (operationPlanId != null) {
            payload.put("tourId", operationPlanId.toString());
            payload.put("operationPlanId", operationPlanId.toString());
        }
        if (bookingId != null) {
            payload.put("bookingId", bookingId.toString());
        }
        if (rosterStudentId != null) {
            payload.put("missingStudentId", rosterStudentId.toString());
        }
        return payload;
    }

    private static String schoolIncidentPath(UUID operationPlanId, UUID incidentId) {
        StringBuilder path = new StringBuilder("/school-rep/incidents?incidentId=").append(incidentId);
        if (operationPlanId != null) {
            path.append("&tourId=").append(operationPlanId);
        }
        return path.toString();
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

    private static String buildIncidentAlertTitle(IncidentCreatedEvent event) {
        String base = buildIncidentTitle(event.incidentType(), event.severity());
        if (!StringUtils.hasText(event.title())) {
            return base;
        }
        return base + " — " + truncate(event.title().trim(), TITLE_SNIPPET_LIMIT);
    }

    private String buildIncidentBody(
            IncidentCreatedEvent event,
            IncidentReport report,
            IncidentDisplayContextService.TourDisplay tour,
            boolean forParents) {
        StringBuilder body = new StringBuilder();
        String tourLine = formatTourLine(tour);
        if (StringUtils.hasText(tourLine)) {
            body.append(tourLine).append('\n');
        }
        if (StringUtils.hasText(event.title())) {
            body.append(event.title().trim()).append('\n');
        }
        body.append("Mức độ: ").append(severityLabel(event.severity()))
                .append(" · Loại: ").append(typeLabel(event.incidentType())).append('\n');

        String location = Optional.ofNullable(report)
                .map(IncidentReport::getLocationText)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .orElse(null);
        if (location != null) {
            body.append("Vị trí: ").append(location).append('\n');
        }

        String description = Optional.ofNullable(report)
                .map(IncidentReport::getDescription)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .orElse(null);
        if (description != null) {
            body.append("Chi tiết: ").append(truncate(description, DESCRIPTION_LIMIT)).append('\n');
        }

        List<String> studentNames = resolveStudentNames(event.affectedStudentIds());
        if (!studentNames.isEmpty()) {
            body.append("HS liên quan (").append(studentNames.size()).append("): ")
                    .append(formatStudentNameList(studentNames))
                    .append('\n');
        }

        body.append(forParents
                ? "Vui lòng mở app VentourKids để xem cập nhật."
                : "Vui lòng mở VentourKids để xem chi tiết và xử lý.");
        return body.toString().trim();
    }

    private List<String> resolveStudentNames(List<UUID> studentIds) {
        if (studentIds == null || studentIds.isEmpty()) {
            return List.of();
        }
        return displayContextService.resolveAffectedStudents(studentIds, null).stream()
                .map(ref -> ref.displayName() == null ? null : ref.displayName().trim())
                .filter(StringUtils::hasText)
                .toList();
    }

    private static String formatStudentNameList(List<String> names) {
        final int maxShown = 8;
        if (names.size() <= maxShown) {
            return String.join(", ", names);
        }
        List<String> shown = names.subList(0, maxShown);
        int remaining = names.size() - maxShown;
        return String.join(", ", shown) + " và " + remaining + " học sinh khác";
    }

    private static String formatTourLine(IncidentDisplayContextService.TourDisplay tour) {
        if (tour == null) {
            return null;
        }
        String tourName = StringUtils.hasText(tour.tourName()) ? tour.tourName().trim() : null;
        String schoolName = StringUtils.hasText(tour.schoolName()) ? tour.schoolName().trim() : null;
        if (tourName == null && schoolName == null) {
            return null;
        }
        if (tourName != null && schoolName != null) {
            return "Tour: " + tourName + " · Trường: " + schoolName;
        }
        if (tourName != null) {
            return "Tour: " + tourName;
        }
        return "Trường: " + schoolName;
    }

    private static String buildIncidentTitle(IncidentType type, IncidentSeverity severity) {
        String typeLabel = typeLabel(type);
        if (severity == IncidentSeverity.CRITICAL || severity == IncidentSeverity.HIGH) {
            return "Cảnh báo: " + typeLabel;
        }
        return "Thông báo: " + typeLabel;
    }

    private static String typeLabel(IncidentType type) {
        return switch (type) {
            case MEDICAL -> "Sự cố y tế";
            case LOST_STUDENT -> "Mất liên lạc học sinh";
            case INJURY -> "Chấn thương";
            case BEHAVIORAL -> "Hành vi";
            case DELAY -> "Chậm trễ / vận chuyển";
            case PROPERTY_DAMAGE -> "Hư hỏng tài sản";
            case OTHER -> "Sự cố tour";
        };
    }

    private static String severityLabel(IncidentSeverity severity) {
        return switch (severity) {
            case LOW -> "Thấp";
            case MEDIUM -> "Trung bình";
            case HIGH -> "Cao";
            case CRITICAL -> "Khẩn cấp";
        };
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() <= max) {
            return trimmed;
        }
        return trimmed.substring(0, Math.max(0, max - 3)) + "...";
    }
}

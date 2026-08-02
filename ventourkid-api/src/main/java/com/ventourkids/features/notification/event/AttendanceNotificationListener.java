package com.ventourkids.features.notification.event;

import com.ventourkids.features.attendance.event.AttendanceSessionClosedEvent;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class AttendanceNotificationListener {

    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;
    private final GuideNotificationRecipientResolver guideRecipientResolver;
    private final JdbcTemplate jdbcTemplate;

    public AttendanceNotificationListener(
            NotificationService notificationService,
            NotificationRecipientResolver recipientResolver,
            GuideNotificationRecipientResolver guideRecipientResolver,
            JdbcTemplate jdbcTemplate) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.guideRecipientResolver = guideRecipientResolver;
        this.jdbcTemplate = jdbcTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSessionClosed(AttendanceSessionClosedEvent event) {
        int absent = value(event.summary(), "absent");
        int late = value(event.summary(), "late");
        int pending = value(event.summary(), "pending");
        if (absent + late + pending == 0) {
            return;
        }
        SessionContext context = loadContext(event.sessionId());
        if (context == null || context.tourId() == null) {
            return;
        }
        Set<UUID> recipients = new LinkedHashSet<>();
        recipients.addAll(guideRecipientResolver.findAssignedGuideAccountIds(context.tourId()));
        recipients.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("TOUR_MANAGER")));
        if (recipients.isEmpty()) {
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("sessionId", event.sessionId().toString());
        payload.put("tourId", context.tourId().toString());
        payload.put("operationPlanId", context.tourId().toString());
        if (context.checkpointId() != null) {
            payload.put("checkpointId", context.checkpointId().toString());
        }
        if (context.planItemId() != null) {
            payload.put("planItemId", context.planItemId().toString());
        }
        payload.put("summary", event.summary());
        payload.put("actionPath", "/tracking?operationPlanId=" + context.tourId());
        payload.put("mobileActionPath", "/attendance/offline?tourId=" + context.tourId());

        notificationService.createInApp(
                NotificationType.ATTENDANCE_ALERT,
                absent > 0 || pending > 0 ? NotificationPriority.HIGH : NotificationPriority.NORMAL,
                NotificationCategory.SAFETY,
                "Cần kiểm tra kết quả điểm danh",
                "Phiên điểm danh đã đóng với " + absent + " vắng, " + late + " muộn, "
                        + pending + " chưa xử lý.",
                event.sessionId(),
                "ATTENDANCE_SESSION",
                payload,
                "attendance.mismatch",
                recipients);
    }

    private SessionContext loadContext(UUID sessionId) {
        return jdbcTemplate.query("""
                SELECT tour_id, operation_checkpoint_id, operation_vehicle_id, operation_plan_item_id
                FROM attendance_sessions
                WHERE id = ?
                """,
                rs -> rs.next()
                        ? new SessionContext(
                                rs.getObject("tour_id", UUID.class),
                                rs.getObject("operation_checkpoint_id", UUID.class),
                                rs.getObject("operation_vehicle_id", UUID.class),
                                rs.getObject("operation_plan_item_id", UUID.class))
                        : null,
                sessionId);
    }

    private static int value(Map<String, Integer> summary, String key) {
        return summary == null || summary.get(key) == null ? 0 : summary.get(key);
    }

    private record SessionContext(UUID tourId, UUID checkpointId, UUID vehicleId, UUID planItemId) {
    }
}

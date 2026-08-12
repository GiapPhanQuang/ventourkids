package com.ventourkids.features.notification.event;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class TrackingNotificationListener {

    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;
    private final GuideNotificationRecipientResolver guideRecipientResolver;

    public TrackingNotificationListener(
            NotificationService notificationService,
            NotificationRecipientResolver recipientResolver,
            GuideNotificationRecipientResolver guideRecipientResolver) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.guideRecipientResolver = guideRecipientResolver;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTrackingAlertRaised(TrackingAlertRaisedEvent event) {
        Set<UUID> recipients = new LinkedHashSet<>();
        recipients.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(
                Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        recipients.addAll(guideRecipientResolver.findAssignedGuideAccountIds(event.operationPlanId()));
        if (recipients.isEmpty()) {
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("alertId", event.alertId().toString());
        payload.put("tourId", event.operationPlanId().toString());
        payload.put("operationPlanId", event.operationPlanId().toString());
        payload.put("alertType", event.alertType());
        payload.put("severity", event.severity());
        payload.put("actionPath", "/tracking?operationPlanId=" + event.operationPlanId());
        payload.put("mobileActionPath", "/tracking/" + event.operationPlanId());

        notificationService.createInApp(
                NotificationType.TRACKER_ALERT,
                mapPriority(event.severity()),
                notificationCategory(event.alertType()),
                event.title(),
                event.message(),
                event.alertId(),
                "TRACKING_ALERT",
                payload,
                "tracking.alert",
                recipients);
    }

    private static NotificationPriority mapPriority(String severity) {
        if ("CRITICAL".equalsIgnoreCase(severity)) {
            return NotificationPriority.CRITICAL;
        }
        if ("WARNING".equalsIgnoreCase(severity)) {
            return NotificationPriority.HIGH;
        }
        return NotificationPriority.NORMAL;
    }

    private static NotificationCategory notificationCategory(String alertType) {
        // A successful geofence entry is an itinerary event, not a safety incident.
        return "GEOFENCE_ENTER".equalsIgnoreCase(alertType)
                ? NotificationCategory.ACTIVITY
                : NotificationCategory.SAFETY;
    }
}

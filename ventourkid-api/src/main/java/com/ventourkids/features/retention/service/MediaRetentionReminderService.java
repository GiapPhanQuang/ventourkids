package com.ventourkids.features.retention.service;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.repository.NotificationRepository;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import com.ventourkids.features.retention.entity.RetentionCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * D-7 / D-3 / D-1 in-app reminders before MEDIA hard-delete after tour COMPLETED.
 */
@Service
public class MediaRetentionReminderService {

    private static final Logger log = LoggerFactory.getLogger(MediaRetentionReminderService.class);

    private final JdbcTemplate jdbcTemplate;
    private final RetentionPolicyResolver policyResolver;
    private final NotificationService notificationService;
    private final ParentNotificationRecipientResolver parentRecipientResolver;
    private final NotificationRepository notificationRepository;
    private final List<Integer> reminderDays;

    public MediaRetentionReminderService(
            JdbcTemplate jdbcTemplate,
            RetentionPolicyResolver policyResolver,
            NotificationService notificationService,
            ParentNotificationRecipientResolver parentRecipientResolver,
            NotificationRepository notificationRepository,
            @Value("${ventourkids.retention.media-reminder-days:7,3,1}") String reminderDaysConfig) {
        this.jdbcTemplate = jdbcTemplate;
        this.policyResolver = policyResolver;
        this.notificationService = notificationService;
        this.parentRecipientResolver = parentRecipientResolver;
        this.notificationRepository = notificationRepository;
        this.reminderDays = parseReminderDays(reminderDaysConfig);
    }

    public int runReminders(LocalDate today) {
        int retentionDays = (int) Math.max(1, policyResolver.resolve(RetentionCategory.MEDIA).duration().toDays());
        int sent = 0;
        for (int daysBefore : reminderDays) {
            if (daysBefore < 0 || daysBefore > retentionDays) {
                continue;
            }
            List<Map<String, Object>> plans = findPlansDue(today, retentionDays, daysBefore);
            for (Map<String, Object> plan : plans) {
                if (sendIfNeeded(plan, daysBefore)) {
                    sent++;
                }
            }
        }
        if (sent > 0) {
            log.info("Media retention reminder: sent for {} plan/day combo(s)", sent);
        }
        return sent;
    }

    private List<Map<String, Object>> findPlansDue(LocalDate today, int retentionDays, int daysBefore) {
        // expires_date = updated_at::date + retentionDays; days_remaining = expires_date - today
        return jdbcTemplate.queryForList("""
                SELECT op.id AS plan_id,
                       COALESCE(tp.name, 'Chuyến trải nghiệm') AS tour_name,
                       (
                           SELECT count(*)
                           FROM tour_media tm
                           WHERE tm.tour_id = op.id
                             AND tm.status = 'APPROVED'
                             AND tm.incident_id IS NULL
                       ) AS media_count
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                WHERE op.status = 'COMPLETED'
                  AND (op.updated_at::date + CAST(? AS int)) = (CAST(? AS date) + CAST(? AS int))
                """,
                retentionDays,
                today,
                daysBefore);
    }

    private boolean sendIfNeeded(Map<String, Object> plan, int daysBefore) {
        UUID planId = (UUID) plan.get("plan_id");
        Number mediaCount = (Number) plan.get("media_count");
        if (planId == null || mediaCount == null || mediaCount.longValue() <= 0) {
            return false;
        }
        String sourceEvent = "media.retention.d" + daysBefore + "." + planId;
        if (notificationRepository.existsBySourceEvent(sourceEvent)) {
            return false;
        }

        Set<UUID> parents = new LinkedHashSet<>(
                parentRecipientResolver.findParentAccountIdsForTourIncludingExpired(planId));
        if (parents.isEmpty()) {
            log.debug("Skip media retention reminder for plan {} — no parents", planId);
            return false;
        }

        String tourName = String.valueOf(plan.getOrDefault("tour_name", "Chuyến trải nghiệm"));
        String title = "Còn " + daysBefore + " ngày: ảnh tour sẽ bị xóa";
        String body = "Ảnh/video của " + tourName + " sẽ bị xóa vĩnh viễn sau "
                + daysBefore + " ngày. Hãy xem và lưu lại những khoảnh khắc quan trọng.";

        Map<String, Object> payload = new HashMap<>();
        payload.put("operationPlanId", planId.toString());
        payload.put("tourName", tourName);
        payload.put("daysRemaining", daysBefore);
        payload.put("mediaCount", mediaCount.longValue());
        payload.put("deepLink", "/dashboard");

        notificationService.createInApp(
                NotificationType.SYSTEM,
                daysBefore <= 1 ? NotificationPriority.HIGH : NotificationPriority.NORMAL,
                NotificationCategory.ACTIVITY,
                title,
                body,
                planId,
                "OPERATION_PLAN",
                payload,
                sourceEvent,
                parents);
        return true;
    }

    private static List<Integer> parseReminderDays(String config) {
        if (config == null || config.isBlank()) {
            return List.of(7, 3, 1);
        }
        return Arrays.stream(config.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Integer::valueOf)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }
}

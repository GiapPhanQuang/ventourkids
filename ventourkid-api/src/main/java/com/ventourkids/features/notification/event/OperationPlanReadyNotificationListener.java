package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.GuideTourAssignmentNotifier;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class OperationPlanReadyNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(OperationPlanReadyNotificationListener.class);
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final NotificationService notificationService;
    private final GuideNotificationRecipientResolver guideRecipientResolver;
    private final GuideTourAssignmentNotifier guideTourAssignmentNotifier;
    private final NotificationRecipientResolver recipientResolver;
    private final ParentNotificationRecipientResolver parentRecipientResolver;
    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    public OperationPlanReadyNotificationListener(
            NotificationService notificationService,
            GuideNotificationRecipientResolver guideRecipientResolver,
            GuideTourAssignmentNotifier guideTourAssignmentNotifier,
            NotificationRecipientResolver recipientResolver,
            ParentNotificationRecipientResolver parentRecipientResolver,
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository) {
        this.notificationService = notificationService;
        this.guideRecipientResolver = guideRecipientResolver;
        this.guideTourAssignmentNotifier = guideTourAssignmentNotifier;
        this.recipientResolver = recipientResolver;
        this.parentRecipientResolver = parentRecipientResolver;
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperationPlanReady(OperationPlanEvents.Ready event) {
        UUID planId = event.operationPlanId();
        OperationPlan plan = operationPlanRepository.findById(planId).orElse(null);
        String tourName = resolveTourName(plan);
        LocalDate tourDate = resolveTourDate(plan);
        String datePart = tourDate != null ? " (ngày " + DATE_FMT.format(tourDate) + ")" : "";

        Set<UUID> guides = guideRecipientResolver.findAssignedGuideAccountIds(planId);
        if (!guides.isEmpty()) {
            notificationService.createInApp(
                    NotificationType.TOUR_READY,
                    NotificationPriority.HIGH,
                    NotificationCategory.ACTIVITY,
                    "Tour bạn phụ trách đã sẵn sàng",
                    buildReadyBody(tourName, tourDate),
                    planId,
                    "OPERATION_PLAN",
                    planPayload(planId, tourName, tourDate, "/operator/operation-plans/" + planId,
                            "/guide/itinerary?tourId=" + planId),
                    "operation_plan.ready",
                    guides);
            if (plan != null) {
                guideTourAssignmentNotifier.emailAssignedGuidesOnReady(plan, guides);
            }
        } else {
            log.info("[OpPlanNotification] No assigned guides for READY plan {} — skip guide TOUR_READY", planId);
        }

        Set<UUID> stakeholders = new LinkedHashSet<>();
        if (plan != null && plan.getBookingId() != null) {
            stakeholders.addAll(recipientResolver.findBookingStakeholderAccountIds(
                    plan.getBookingId(), true, true));
        }
        Set<UUID> parents = new LinkedHashSet<>(parentRecipientResolver.findParentAccountIdsForTour(planId));
        parents.removeAll(guides);
        stakeholders.removeAll(guides);
        stakeholders.removeAll(parents);

        String readyBody = tourName + datePart
                + " đã hoàn tất kế hoạch vận hành và sẵn sàng khởi hành. Theo dõi trên VentourKids.";
        lifecycleEmailDispatcher.send(
                stakeholders,
                event.actorAccountId(),
                "Tour đã sẵn sàng – VentourKids",
                "Tour đã sẵn sàng",
                readyBody);
        lifecycleEmailDispatcher.send(
                parents,
                event.actorAccountId(),
                "Tour của con đã sẵn sàng – VentourKids",
                "Tour đã sẵn sàng",
                readyBody);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperationPlanStarted(OperationPlanEvents.Started event) {
        notifyTourLifecycle(event.operationPlanId(), true);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperationPlanCompleted(OperationPlanEvents.Completed event) {
        notifyTourLifecycle(event.operationPlanId(), false);
    }

    private void notifyTourLifecycle(UUID planId, boolean started) {
        OperationPlan plan = operationPlanRepository.findById(planId).orElse(null);
        String tourName = resolveTourName(plan);
        LocalDate tourDate = resolveTourDate(plan);

        Set<UUID> parentIds = new LinkedHashSet<>(parentRecipientResolver.findParentAccountIdsForTour(planId));
        Set<UUID> guideIds = new LinkedHashSet<>(guideRecipientResolver.findAssignedGuideAccountIds(planId));
        Set<UUID> otherIds = new LinkedHashSet<>();
        if (plan != null && plan.getBookingId() != null) {
            otherIds.addAll(recipientResolver.findBookingStakeholderAccountIds(plan.getBookingId(), true, true));
        }
        parentIds.removeAll(guideIds);
        otherIds.removeAll(parentIds);
        otherIds.removeAll(guideIds);
        if (parentIds.isEmpty() && guideIds.isEmpty() && otherIds.isEmpty()) {
            log.info("[OpPlanNotification] No recipients for plan {} lifecycle started={}", planId, started);
            return;
        }

        String title = started ? "Tour đã bắt đầu" : "Tour đã hoàn tất";
        String body = started
                ? tourName + " đã bắt đầu. Bạn có thể theo dõi lịch trình trong ứng dụng."
                : tourName + " đã hoàn tất. Cảm ơn bạn đã đồng hành cùng VentourKids.";
        NotificationPriority priority = started ? NotificationPriority.HIGH : NotificationPriority.NORMAL;
        String sourceEvent = started ? "operation_plan.started" : "operation_plan.completed";
        String webPath = "/tracking?operationPlanId=" + planId;
        String completedPath = "/notifications";

        sendLifecycle(
                planId, tourName, tourDate, title, body, priority, sourceEvent, webPath,
                started ? "/guide/itinerary?tourId=" + planId : completedPath,
                guideIds);
        sendLifecycle(
                planId, tourName, tourDate, title, body, priority, sourceEvent, webPath,
                started ? "/parent/dashboard?tourId=" + planId : completedPath,
                parentIds);
        sendLifecycle(
                planId, tourName, tourDate, title, body, priority, sourceEvent, webPath,
                completedPath,
                otherIds);

        lifecycleEmailDispatcher.send(
                guideIds, null, title + " – VentourKids", title, body);
        lifecycleEmailDispatcher.send(
                parentIds, null, title + " – VentourKids", title, body);
        lifecycleEmailDispatcher.send(
                otherIds, null, title + " – VentourKids", title, body);
    }

    private void sendLifecycle(
            UUID planId,
            String tourName,
            LocalDate tourDate,
            String title,
            String body,
            NotificationPriority priority,
            String sourceEvent,
            String actionPath,
            String mobileActionPath,
            Set<UUID> recipients) {
        if (recipients.isEmpty()) {
            return;
        }
        notificationService.createInApp(
                NotificationType.TOUR_STATUS_UPDATE,
                priority,
                NotificationCategory.ACTIVITY,
                title,
                body,
                planId,
                "OPERATION_PLAN",
                planPayload(planId, tourName, tourDate, actionPath, mobileActionPath),
                sourceEvent,
                recipients);
    }

    private String resolveTourName(OperationPlan plan) {
        if (plan == null || plan.getBookingId() == null) {
            return "Tour";
        }
        return bookingRepository.findById(plan.getBookingId())
                .map(Booking::getTourPackageId)
                .flatMap(tourPackageRepository::findById)
                .map(TourPackage::getName)
                .filter(StringUtils::hasText)
                .orElseGet(() -> "Booking " + plan.getBookingId().toString().substring(0, 8));
    }

    private LocalDate resolveTourDate(OperationPlan plan) {
        if (plan == null) {
            return null;
        }
        if (plan.getPlannedDate() != null) {
            return plan.getPlannedDate();
        }
        return bookingRepository.findById(plan.getBookingId())
                .map(Booking::getDesiredTourDate)
                .orElse(null);
    }

    private static String buildReadyBody(String tourName, LocalDate tourDate) {
        String name = StringUtils.hasText(tourName) ? tourName : "Tour";
        if (tourDate != null) {
            return name + " (ngày " + DATE_FMT.format(tourDate)
                    + ") đã hoàn tất kế hoạch vận hành. Mở app để xem lịch trình và chuẩn bị.";
        }
        return name + " đã hoàn tất kế hoạch vận hành. Mở app để xem lịch trình và chuẩn bị.";
    }

    private static Map<String, Object> planPayload(
            UUID planId,
            String tourName,
            LocalDate tourDate,
            String actionPath,
            String mobileActionPath) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("actionPath", actionPath);
        payload.put("mobileActionPath", mobileActionPath);
        payload.put("tourId", planId.toString());
        payload.put("operationPlanId", planId.toString());
        if (tourDate != null) {
            payload.put("tourDate", tourDate.toString());
        }
        if (StringUtils.hasText(tourName)) {
            payload.put("tourName", tourName);
        }
        return payload;
    }
}

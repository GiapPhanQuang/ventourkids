package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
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
    private final NotificationRecipientResolver recipientResolver;
    private final ParentNotificationRecipientResolver parentRecipientResolver;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    public OperationPlanReadyNotificationListener(
            NotificationService notificationService,
            GuideNotificationRecipientResolver guideRecipientResolver,
            NotificationRecipientResolver recipientResolver,
            ParentNotificationRecipientResolver parentRecipientResolver,
            OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository) {
        this.notificationService = notificationService;
        this.guideRecipientResolver = guideRecipientResolver;
        this.recipientResolver = recipientResolver;
        this.parentRecipientResolver = parentRecipientResolver;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperationPlanReady(OperationPlanEvents.Ready event) {
        UUID planId = event.operationPlanId();
        Set<UUID> recipients = guideRecipientResolver.findAssignedGuideAccountIds(planId);
        if (recipients.isEmpty()) {
            log.info("[OpPlanNotification] No assigned guides for READY plan {} — skip TOUR_READY", planId);
            return;
        }

        OperationPlan plan = operationPlanRepository.findById(planId).orElse(null);
        String tourName = resolveTourName(plan);
        LocalDate tourDate = resolveTourDate(plan);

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
                recipients);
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
        Set<UUID> recipients = new LinkedHashSet<>(parentRecipientResolver.findParentAccountIdsForTour(planId));
        if (plan != null && plan.getBookingId() != null) {
            recipients.addAll(recipientResolver.findBookingStakeholderAccountIds(plan.getBookingId(), true, false));
        }
        // Guides also need START/COMPLETE push (Ready already notifies them separately).
        recipients.addAll(guideRecipientResolver.findAssignedGuideAccountIds(planId));
        if (recipients.isEmpty()) {
            log.info("[OpPlanNotification] No recipients for plan {} lifecycle started={}", planId, started);
            return;
        }

        String title = started ? "Tour đã bắt đầu" : "Tour đã hoàn tất";
        String body = started
                ? tourName + " đã bắt đầu. Bạn có thể theo dõi lịch trình và livestream trong ứng dụng."
                : tourName + " đã hoàn tất. Cảm ơn bạn đã đồng hành cùng VentourKids.";
        notificationService.createInApp(
                NotificationType.TOUR_STATUS_UPDATE,
                started ? NotificationPriority.HIGH : NotificationPriority.NORMAL,
                NotificationCategory.ACTIVITY,
                title,
                body,
                planId,
                "OPERATION_PLAN",
                planPayload(planId, tourName, tourDate, "/tracking?operationPlanId=" + planId,
                        started ? "/guide/itinerary?tourId=" + planId : "/notifications"),
                started ? "operation_plan.started" : "operation_plan.completed",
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

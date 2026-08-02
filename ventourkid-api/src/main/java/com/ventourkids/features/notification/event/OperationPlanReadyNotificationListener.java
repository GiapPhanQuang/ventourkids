package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * When an operation plan is locked to READY, notify assigned tour guides via the
 * existing in-app notification center (same store / SSE used by web).
 */
@Component
public class OperationPlanReadyNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(OperationPlanReadyNotificationListener.class);
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final NotificationService notificationService;
    private final GuideNotificationRecipientResolver guideRecipientResolver;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    public OperationPlanReadyNotificationListener(
            NotificationService notificationService,
            GuideNotificationRecipientResolver guideRecipientResolver,
            OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository) {
        this.notificationService = notificationService;
        this.guideRecipientResolver = guideRecipientResolver;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperationPlanReady(OperationPlanEvents.Ready event) {
        UUID planId = event.operationPlanId();
        Set<UUID> recipients = guideRecipientResolver.findAssignedGuideAccountIds(planId);
        if (recipients.isEmpty()) {
            log.debug("[OpPlanReadyNotification] No assigned guides for plan {}", planId);
            return;
        }

        OperationPlan plan = operationPlanRepository.findById(planId).orElse(null);
        String tourName = resolveTourName(plan);
        LocalDate tourDate = plan != null ? plan.getPlannedDate() : null;
        if (tourDate == null && plan != null) {
            tourDate = bookingRepository.findById(plan.getBookingId())
                    .map(Booking::getDesiredTourDate)
                    .orElse(null);
        }

        String title = "Tour bạn phụ trách đã sẵn sàng";
        String body = buildBody(tourName, tourDate);
        String mobileActionPath = "/guide/dashboard";
        if (planId != null) {
            mobileActionPath = "/guide/itinerary?tourId=" + planId;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("actionPath", "/operation-plans/" + planId);
        payload.put("mobileActionPath", mobileActionPath);
        payload.put("tourId", planId.toString());
        payload.put("operationPlanId", planId.toString());
        if (tourDate != null) {
            payload.put("tourDate", tourDate.toString());
        }
        if (StringUtils.hasText(tourName)) {
            payload.put("tourName", tourName);
        }

        UUID notificationId = notificationService.createInApp(
                NotificationType.TOUR_READY,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                title,
                body,
                planId,
                "OPERATION_PLAN",
                payload,
                "operation_plan.ready",
                recipients);
        log.info("[OpPlanReadyNotification] Sent TOUR_READY notification {} to {} guides for plan {}",
                notificationId, recipients.size(), planId);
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

    private static String buildBody(String tourName, LocalDate tourDate) {
        String name = StringUtils.hasText(tourName) ? tourName : "Tour";
        if (tourDate != null) {
            return name + " (ngày " + DATE_FMT.format(tourDate)
                    + ") đã hoàn tất kế hoạch vận hành. Mở app để xem lịch trình và chuẩn bị.";
        }
        return name + " đã hoàn tất kế hoạch vận hành. Mở app để xem lịch trình và chuẩn bị.";
    }
}

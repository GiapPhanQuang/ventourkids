package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.TourCancellationStatus;
import com.ventourkids.features.booking.event.TourCancellationLifecycleEvent;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class TourCancellationNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(TourCancellationNotificationListener.class);
    private static final Locale VI = Locale.forLanguageTag("vi-VN");

    private final NotificationService notificationService;
    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final NotificationRecipientResolver recipientResolver;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    public TourCancellationNotificationListener(
            NotificationService notificationService,
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            NotificationRecipientResolver recipientResolver,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository) {
        this.notificationService = notificationService;
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.recipientResolver = recipientResolver;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTourCancellationLifecycle(TourCancellationLifecycleEvent event) {
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        if (booking == null) {
            log.warn("[TourCancellation] Booking {} not found for cancellation {}",
                    event.bookingId(), event.cancellationId());
            return;
        }
        String tourName = resolveTourName(booking);
        if (event.status() == TourCancellationStatus.REQUESTED) {
            notifyRequested(booking, tourName, event);
        } else if (event.status() == TourCancellationStatus.REJECTED) {
            notifyRejected(booking, tourName, event);
        }
    }

    private void notifyRequested(Booking booking, String tourName, TourCancellationLifecycleEvent event) {
        Set<UUID> managers = new LinkedHashSet<>(
                recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("TOUR_MANAGER", "ADMIN")));
        Set<UUID> sales = recipientResolver.findBookingStakeholderAccountIds(booking.getId(), false, true);
        managers.addAll(sales);
        if (event.actorAccountId() != null) {
            managers.remove(event.actorAccountId());
        }
        if (managers.isEmpty()) {
            log.info("[TourCancellation] No TM/sales to notify for request on booking {}", booking.getId());
            return;
        }

        String refundHint = formatRefundHint(event.suggestedRefund());
        String reasonPart = StringUtils.hasText(event.reason()) ? " Lý do: " + event.reason().trim() : "";
        String title = "Yêu cầu hủy chuyến đã chốt";
        String body = "Booking " + tourName + " có yêu cầu hủy chuyến." + refundHint + reasonPart
                + " Vui lòng mở VentourKids để duyệt hoặc từ chối.";

        Map<String, Object> payload = basePayload(booking, "/tour-manager/tour-cancellations");
        payload.put("cancellationId", event.cancellationId().toString());
        payload.put("cancellationStatus", TourCancellationStatus.REQUESTED.name());
        if (StringUtils.hasText(event.reason())) {
            payload.put("reason", event.reason().trim());
        }

        notificationService.createInApp(
                NotificationType.BOOKING_UPDATE,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                title,
                body,
                booking.getId(),
                "BOOKING",
                payload,
                "tour_cancellation.requested",
                managers);

        lifecycleEmailDispatcher.send(
                managers,
                event.actorAccountId(),
                "Yêu cầu hủy chuyến – VentourKids",
                title,
                body);
    }

    private void notifyRejected(Booking booking, String tourName, TourCancellationLifecycleEvent event) {
        Set<UUID> stakeholders = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(booking.getId(), true, true));
        if (event.actorAccountId() != null) {
            stakeholders.remove(event.actorAccountId());
        }
        if (stakeholders.isEmpty()) {
            log.info("[TourCancellation] No school/sales to notify for reject on booking {}", booking.getId());
            return;
        }

        String reasonPart = StringUtils.hasText(event.reason())
                ? " Lý do từ chối: " + event.reason().trim()
                : "";
        String title = "Yêu cầu hủy chuyến bị từ chối";
        String body = "Yêu cầu hủy chuyến của booking " + tourName + " đã bị từ chối." + reasonPart;

        Map<String, Object> payload = basePayload(booking, "/sales/bookings/" + booking.getId());
        payload.put("cancellationId", event.cancellationId().toString());
        payload.put("cancellationStatus", TourCancellationStatus.REJECTED.name());
        if (StringUtils.hasText(event.reason())) {
            payload.put("rejectionReason", event.reason().trim());
        }

        notificationService.createInApp(
                NotificationType.BOOKING_UPDATE,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                title,
                body,
                booking.getId(),
                "BOOKING",
                payload,
                "tour_cancellation.rejected",
                stakeholders);

        lifecycleEmailDispatcher.send(
                stakeholders,
                event.actorAccountId(),
                "Yêu cầu hủy chuyến bị từ chối – VentourKids",
                title,
                body);
    }

    private Map<String, Object> basePayload(Booking booking, String actionPath) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("bookingId", booking.getId().toString());
        payload.put("actionPath", actionPath);
        payload.put("mobileActionPath", "/notifications");
        return payload;
    }

    private static String formatRefundHint(BigDecimal suggested) {
        if (suggested == null) {
            return "";
        }
        return " Gợi ý hoàn: " + NumberFormat.getCurrencyInstance(VI).format(suggested) + ".";
    }

    private String resolveTourName(Booking booking) {
        if (booking.getTourPackageId() == null) {
            return "tour";
        }
        return tourPackageRepository.findById(booking.getTourPackageId())
                .map(TourPackage::getName)
                .filter(StringUtils::hasText)
                .orElse("tour");
    }
}

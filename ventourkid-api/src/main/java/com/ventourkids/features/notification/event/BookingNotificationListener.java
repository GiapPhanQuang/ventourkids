package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.event.BookingStatusChangedEvent;
import com.ventourkids.features.booking.event.TransactionCreatedEvent;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.text.NumberFormat;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class BookingNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(BookingNotificationListener.class);

    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;
    private final BookingRepository bookingRepository;
    private final ContractRepository contractRepository;
    private final TourPackageRepository tourPackageRepository;
    private final OperationPlanRepository operationPlanRepository;

    public BookingNotificationListener(
            NotificationService notificationService,
            NotificationRecipientResolver recipientResolver,
            BookingRepository bookingRepository,
            ContractRepository contractRepository,
            TourPackageRepository tourPackageRepository,
            OperationPlanRepository operationPlanRepository) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.bookingRepository = bookingRepository;
        this.contractRepository = contractRepository;
        this.tourPackageRepository = tourPackageRepository;
        this.operationPlanRepository = operationPlanRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingStatusChanged(BookingStatusChangedEvent event) {
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        if (booking == null) {
            return;
        }

        String tourName = resolveTourName(booking);
        Set<UUID> stakeholders = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(booking.getId(), true, true));
        if (!stakeholders.isEmpty()) {
            Map<String, Object> payload = baseBookingPayload(booking);
            payload.put("fromStatus", event.fromStatus().name());
            payload.put("toStatus", event.toStatus().name());
            payload.put("transitionEvent", event.transitionEvent().name());
            notificationService.createInApp(
                    NotificationType.BOOKING_UPDATE,
                    mapBookingPriority(event.toStatus()),
                    NotificationCategory.ACTIVITY,
                    event.toStatus() == BookingStatus.CONFIRMED
                            ? "Chuyến tham quan đã được xác nhận"
                            : "Cập nhật booking",
                    event.toStatus() == BookingStatus.CONFIRMED
                            ? "Booking " + tourName
                                    + " đã xác nhận. Kế hoạch vận hành đã được tạo — operator sẽ tiếp nhận."
                            : "Booking " + tourName + " đã chuyển sang trạng thái "
                                    + statusLabel(event.toStatus()) + ".",
                    booking.getId(),
                    "BOOKING",
                    payload,
                    "booking.status_changed",
                    stakeholders);
        } else {
            log.debug("[BookingNotification] No school/sales recipients for booking {}", booking.getId());
        }

        if (event.toStatus() == BookingStatus.CONFIRMED) {
            notifyOperatorsTourConfirmed(booking, tourName);
        }
    }

    /**
     * Sale hoàn tất hợp đồng → CONFIRMED + op-plan queue. Operator/TM nhận realtime (SSE + badge).
     */
    private void notifyOperatorsTourConfirmed(Booking booking, String tourName) {
        Set<UUID> operators = new LinkedHashSet<>(recipientResolver.findActiveAccountIdsByRoleTypes(
                Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        if (operators.isEmpty()) {
            log.info("[BookingNotification] No operators to notify for confirmed booking {}", booking.getId());
            return;
        }

        UUID planId = operationPlanRepository.findByBookingId(booking.getId())
                .map(plan -> plan.getId())
                .orElse(null);
        Map<String, Object> payload = new HashMap<>();
        payload.put("bookingId", booking.getId().toString());
        // Queue tổng — operator phải "Nhận" trước khi vào workspace từng plan.
        payload.put("actionPath", "/operator/operation-plans");
        payload.put("mobileActionPath", "/notifications");
        if (planId != null) {
            payload.put("operationPlanId", planId.toString());
        }
        if (booking.getTourPackageId() != null) {
            payload.put("tourPackageId", booking.getTourPackageId().toString());
        }
        if (booking.getDesiredTourDate() != null) {
            payload.put("tourDate", booking.getDesiredTourDate().toString());
        }

        String dateHint = booking.getDesiredTourDate() != null
                ? " (ngày " + booking.getDesiredTourDate() + ")"
                : "";
        notificationService.createInApp(
                NotificationType.BOOKING_UPDATE,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Chuyến mới cần lập kế hoạch vận hành",
                "Booking " + tourName + dateHint
                        + " đã được Sales xác nhận. Vào hàng đợi kế hoạch vận hành để nhận và lên kế hoạch.",
                planId != null ? planId : booking.getId(),
                planId != null ? "OPERATION_PLAN" : "BOOKING",
                payload,
                "booking.confirmed_for_operations",
                operators);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransactionCreated(TransactionCreatedEvent event) {
        if (event.contractId() == null) {
            return;
        }
        Contract contract = contractRepository.findById(event.contractId()).orElse(null);
        if (contract == null || contract.getBookingVersion() == null
                || contract.getBookingVersion().getBooking() == null) {
            return;
        }
        Booking booking = contract.getBookingVersion().getBooking();
        Set<UUID> recipients = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(booking.getId(), true, true));
        if (recipients.isEmpty()) {
            return;
        }

        Map<String, Object> payload = baseBookingPayload(booking);
        payload.put("contractId", event.contractId().toString());
        payload.put("transactionId", event.transactionId().toString());
        payload.put("transactionType", event.type().name());
        payload.put("amount", event.amount() != null ? event.amount().toPlainString() : "");

        String amountText = event.amount() == null
                ? "một giao dịch mới"
                : NumberFormat.getCurrencyInstance(Locale.forLanguageTag("vi-VN")).format(event.amount());
        notificationService.createInApp(
                NotificationType.PAYMENT_UPDATE,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Cập nhật thanh toán",
                "Booking " + resolveTourName(booking) + " có cập nhật thanh toán: " + amountText + ".",
                event.transactionId(),
                "PAYMENT",
                payload,
                "payment.updated",
                recipients);
    }

    private Map<String, Object> baseBookingPayload(Booking booking) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("bookingId", booking.getId().toString());
        payload.put("actionPath", "/sales/bookings/" + booking.getId());
        payload.put("mobileActionPath", "/notifications");
        if (booking.getTourPackageId() != null) {
            payload.put("tourPackageId", booking.getTourPackageId().toString());
        }
        return payload;
    }

    private String resolveTourName(Booking booking) {
        if (booking == null || booking.getTourPackageId() == null) {
            return "tour";
        }
        return tourPackageRepository.findById(booking.getTourPackageId())
                .map(TourPackage::getName)
                .filter(StringUtils::hasText)
                .orElse("tour");
    }

    private static NotificationPriority mapBookingPriority(BookingStatus status) {
        return switch (status) {
            case CANCELLED -> NotificationPriority.HIGH;
            case CONFIRMED, ONGOING, COMPLETED -> NotificationPriority.HIGH;
            default -> NotificationPriority.NORMAL;
        };
    }

    private static String statusLabel(BookingStatus status) {
        return switch (status) {
            case DRAFT -> "bản nháp";
            case PENDING -> "chờ tiếp nhận";
            case IN_CONSULTATION -> "đang tư vấn";
            case PROPOSAL_SENT -> "đã gửi đề xuất";
            case ACCEPTED -> "đã chấp nhận đề xuất";
            case CONFIRMED -> "đã xác nhận tour";
            case ONGOING -> "đang diễn ra";
            case COMPLETED -> "đã hoàn tất";
            case CANCELLED -> "đã hủy";
        };
    }
}

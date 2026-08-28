package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.event.ContractReviewSubmittedEvent;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.util.Set;
import java.util.UUID;

@Component
public class ContractReviewNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(ContractReviewNotificationListener.class);

    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final NotificationRecipientResolver recipientResolver;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    public ContractReviewNotificationListener(
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            NotificationRecipientResolver recipientResolver,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository) {
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.recipientResolver = recipientResolver;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onContractReviewSubmitted(ContractReviewSubmittedEvent event) {
        Booking booking = event.bookingId() == null
                ? null
                : bookingRepository.findById(event.bookingId()).orElse(null);
        String tourName = resolveTourName(booking);

        if (event.status() == ContractStatus.PENDING_REVIEW) {
            Set<UUID> managers = recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("TOUR_MANAGER"));
            if (managers.isEmpty()) {
                log.info("[ContractReview] No TM to email for contract {}", event.contractId());
                return;
            }
            lifecycleEmailDispatcher.send(
                    managers,
                    event.actorAccountId(),
                    "Hợp đồng chờ duyệt – VentourKids",
                    "Hợp đồng chờ duyệt",
                    "Hợp đồng booking " + tourName
                            + " đã được Sales gửi duyệt. Vui lòng mở VentourKids để xem và phê duyệt.");
            return;
        }

        if (event.status() == ContractStatus.APPROVED_FOR_SIGNING && booking != null) {
            Set<UUID> sales = recipientResolver.findBookingStakeholderAccountIds(
                    booking.getId(), false, true);
            lifecycleEmailDispatcher.send(
                    sales,
                    event.actorAccountId(),
                    "Hợp đồng sẵn sàng ký – VentourKids",
                    "Hợp đồng sẵn sàng ký",
                    "Hợp đồng booking " + tourName
                            + " đã được duyệt / tự động sẵn sàng ký. Tiếp tục đính bản ký trên VentourKids.");
        }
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
}

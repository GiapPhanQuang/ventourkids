package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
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

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * In-app notifications for roster confirmation and plan review workflow.
 */
@Component
public class OperationPlanWorkflowNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(OperationPlanWorkflowNotificationListener.class);

    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;
    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final OperationPlanRepository operationPlanRepository;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    public OperationPlanWorkflowNotificationListener(
            NotificationService notificationService,
            NotificationRecipientResolver recipientResolver,
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            OperationPlanRepository operationPlanRepository,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.operationPlanRepository = operationPlanRepository;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRosterConfirmRequested(OperationPlanEvents.RosterConfirmRequested event) {
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        if (booking == null) {
            return;
        }
        String tourName = resolveTourName(booking);
        Set<UUID> school = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(event.bookingId(), true, false));
        if (event.actorAccountId() != null) {
            school.remove(event.actorAccountId());
        }
        if (school.isEmpty()) {
            log.info("[OpPlanWorkflow] No school recipients for roster confirm request plan {}",
                    event.operationPlanId());
            return;
        }
        Map<String, Object> payload = basePayload(
                event.operationPlanId(),
                event.bookingId(),
                "/school-rep/bookings/" + event.bookingId() + "/plan");
        notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Yêu cầu xác nhận sĩ số",
                "Danh sách học sinh chuyến " + tourName
                        + " đã được cập nhật. Vui lòng mở kế hoạch và bấm \"Xác nhận sĩ số\".",
                event.operationPlanId(),
                "OPERATION_PLAN",
                payload,
                "operation_plan.roster_confirm_requested",
                school);
        lifecycleEmailDispatcher.send(
                school,
                event.actorAccountId(),
                "Yêu cầu xác nhận sĩ số – VentourKids",
                "Yêu cầu xác nhận sĩ số",
                "Danh sách học sinh chuyến " + tourName
                        + " đã được cập nhật. Vui lòng mở kế hoạch trên VentourKids và bấm \"Xác nhận sĩ số\".");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRosterConfirmedBySchool(OperationPlanEvents.RosterConfirmedBySchool event) {
        OperationPlan plan = operationPlanRepository.findById(event.operationPlanId()).orElse(null);
        if (plan == null) {
            return;
        }
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        String tourName = resolveTourName(booking);
        Set<UUID> operators = new LinkedHashSet<>();
        if (plan.getLeadOperatorStaffProfileId() != null) {
            operators.addAll(recipientResolver.findAccountIdsByProfileIds(
                    Set.of(plan.getLeadOperatorStaffProfileId())));
        }
        if (operators.isEmpty()) {
            operators.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(
                    Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        }
        if (event.actorAccountId() != null) {
            operators.remove(event.actorAccountId());
        }
        if (operators.isEmpty()) {
            log.info("[OpPlanWorkflow] No operator recipients after school roster confirm plan {}",
                    event.operationPlanId());
            return;
        }
        Map<String, Object> payload = basePayload(
                event.operationPlanId(),
                event.bookingId(),
                "/operator/operation-plans/" + event.operationPlanId());
        notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Trường đã xác nhận sĩ số",
                "Nhà trường đã xác nhận sĩ số chuyến " + tourName
                        + ". Bạn có thể tiếp tục chốt danh sách và lên kế hoạch.",
                event.operationPlanId(),
                "OPERATION_PLAN",
                payload,
                "operation_plan.roster_confirmed_by_school",
                operators);
        lifecycleEmailDispatcher.send(
                operators,
                event.actorAccountId(),
                "Trường đã xác nhận sĩ số – VentourKids",
                "Trường đã xác nhận sĩ số",
                "Nhà trường đã xác nhận sĩ số chuyến " + tourName
                        + ". Bạn có thể tiếp tục chốt danh sách và lên kế hoạch trên VentourKids.");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSubmittedForReview(OperationPlanEvents.SubmittedForReview event) {
        OperationPlan plan = operationPlanRepository.findById(event.operationPlanId()).orElse(null);
        Booking booking = plan != null && plan.getBookingId() != null
                ? bookingRepository.findById(plan.getBookingId()).orElse(null)
                : null;
        String tourName = resolveTourName(booking);
        Set<UUID> managers = new LinkedHashSet<>(
                recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("TOUR_MANAGER")));
        if (event.actorAccountId() != null) {
            managers.remove(event.actorAccountId());
        }
        if (managers.isEmpty()) {
            log.info("[OpPlanWorkflow] No managers to notify for submit review plan {}",
                    event.operationPlanId());
            return;
        }
        Map<String, Object> payload = basePayload(
                event.operationPlanId(),
                plan != null ? plan.getBookingId() : null,
                "/tour-manager/operation-plans/" + event.operationPlanId() + "/review");
        notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Kế hoạch vận hành chờ duyệt",
                "Operator đã gửi duyệt kế hoạch chuyến " + tourName
                        + ". Mở trang duyệt để xem và phê duyệt.",
                event.operationPlanId(),
                "OPERATION_PLAN",
                payload,
                "operation_plan.submitted_for_review",
                managers);
        lifecycleEmailDispatcher.send(
                managers,
                event.actorAccountId(),
                "Kế hoạch vận hành chờ duyệt – VentourKids",
                "Kế hoạch vận hành chờ duyệt",
                "Operator đã gửi duyệt kế hoạch chuyến " + tourName
                        + ". Mở VentourKids để xem và phê duyệt.");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReviewDecided(OperationPlanEvents.ReviewDecided event) {
        OperationPlan plan = operationPlanRepository.findById(event.operationPlanId()).orElse(null);
        if (plan == null || plan.getLeadOperatorStaffProfileId() == null) {
            return;
        }
        Booking booking = plan.getBookingId() != null
                ? bookingRepository.findById(plan.getBookingId()).orElse(null)
                : null;
        String tourName = resolveTourName(booking);
        Set<UUID> lead = new LinkedHashSet<>(recipientResolver.findAccountIdsByProfileIds(
                Set.of(plan.getLeadOperatorStaffProfileId())));
        if (event.actorAccountId() != null) {
            lead.remove(event.actorAccountId());
        }
        if (lead.isEmpty()) {
            return;
        }
        Map<String, Object> payload = basePayload(
                event.operationPlanId(),
                plan.getBookingId(),
                "/operator/operation-plans/" + event.operationPlanId());
        String title = event.approved() ? "Kế hoạch đã được duyệt" : "Kế hoạch bị trả về chỉnh sửa";
        String body = event.approved()
                ? "Tour Manager đã duyệt kế hoạch chuyến " + tourName + ". Tiếp tục hoàn tất điều kiện sẵn sàng."
                : "Tour Manager trả về kế hoạch chuyến " + tourName
                        + (StringUtils.hasText(event.note()) ? ". Ghi chú: " + event.note().trim() : ".");
        notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                title,
                body,
                event.operationPlanId(),
                "OPERATION_PLAN",
                payload,
                event.approved() ? "operation_plan.approved" : "operation_plan.returned",
                lead);
        lifecycleEmailDispatcher.send(
                lead,
                event.actorAccountId(),
                title + " – VentourKids",
                title,
                body + " Vui lòng mở VentourKids để tiếp tục.");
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

    private static Map<String, Object> basePayload(UUID planId, UUID bookingId, String actionPath) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("actionPath", actionPath);
        payload.put("mobileActionPath", "/notifications");
        if (planId != null) {
            payload.put("operationPlanId", planId.toString());
            payload.put("tourId", planId.toString());
        }
        if (bookingId != null) {
            payload.put("bookingId", bookingId.toString());
        }
        return payload;
    }
}

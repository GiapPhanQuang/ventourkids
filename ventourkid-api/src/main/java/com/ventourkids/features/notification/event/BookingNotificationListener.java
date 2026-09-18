package com.ventourkids.features.notification.event;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingTransferHistory;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.event.BookingStatusChangedEvent;
import com.ventourkids.features.booking.event.TransactionCreatedEvent;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.service.BookingAssignedEvent;
import com.ventourkids.features.booking.service.BookingTransitionEvent;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.SalesStaffProfile;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import com.ventourkids.integration.email.EmailClient;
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
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class BookingNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(BookingNotificationListener.class);
    private static final DateTimeFormatter TOUR_DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;
    private final GuideNotificationRecipientResolver guideRecipientResolver;
    private final ParentNotificationRecipientResolver parentRecipientResolver;
    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final BookingRepository bookingRepository;
    private final ContractRepository contractRepository;
    private final TourPackageRepository tourPackageRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final SalesStaffProfileRepository salesStaffProfileRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final AccountRepository accountRepository;
    private final EmailClient emailClient;

    public BookingNotificationListener(
            NotificationService notificationService,
            NotificationRecipientResolver recipientResolver,
            GuideNotificationRecipientResolver guideRecipientResolver,
            ParentNotificationRecipientResolver parentRecipientResolver,
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            BookingRepository bookingRepository,
            ContractRepository contractRepository,
            TourPackageRepository tourPackageRepository,
            OperationPlanRepository operationPlanRepository,
            SalesStaffProfileRepository salesStaffProfileRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            AccountRepository accountRepository,
            EmailClient emailClient) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.guideRecipientResolver = guideRecipientResolver;
        this.parentRecipientResolver = parentRecipientResolver;
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.bookingRepository = bookingRepository;
        this.contractRepository = contractRepository;
        this.tourPackageRepository = tourPackageRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.salesStaffProfileRepository = salesStaffProfileRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.accountRepository = accountRepository;
        this.emailClient = emailClient;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingStatusChanged(BookingStatusChangedEvent event) {
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        if (booking == null) {
            return;
        }

        String tourName = resolveTourName(booking);
        // ADR-ALT-ASSIGN: SUBMIT → PENDING luôn do BookingAssignedEvent thông báo (gán được hoặc pool trống).
        if (event.transitionEvent() == BookingTransitionEvent.SUBMIT
                && event.toStatus() == BookingStatus.PENDING) {
            return;
        }
        if (event.transitionEvent() == BookingTransitionEvent.CLAIM
                && event.toStatus() == BookingStatus.IN_CONSULTATION) {
            // Auto-assign / sale bận CLAIM kèm BookingAssignedEvent — tránh gửi trùng "đã tiếp nhận".
            if ("AUTO_ASSIGN".equals(event.reason()) || "SALE_DECLINE".equals(event.reason())) {
                return;
            }
            notifySchoolBookingClaimed(booking, tourName, event);
            notifyAssignedSales(booking, tourName, event);
            return;
        }

        Set<UUID> stakeholders = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(booking.getId(), true, true));
        if (!stakeholders.isEmpty()) {
            Map<String, Object> payload = baseBookingPayload(booking, "/sales/bookings/" + booking.getId());
            payload.put("fromStatus", event.fromStatus().name());
            payload.put("toStatus", event.toStatus().name());
            payload.put("transitionEvent", event.transitionEvent().name());
            boolean rejected = event.transitionEvent() == BookingTransitionEvent.PROPOSAL_REJECTED;
            if (rejected && StringUtils.hasText(event.reason())) {
                payload.put("reason", event.reason());
            }
            String title;
            String body;
            if (event.toStatus() == BookingStatus.CONFIRMED) {
                title = "Chuyến tham quan đã được xác nhận";
                body = "Booking " + tourName
                        + " đã xác nhận. Kế hoạch vận hành đã được tạo — operator sẽ tiếp nhận.";
            } else if (rejected) {
                title = "Trường đã từ chối đề xuất";
                body = buildProposalRejectedBody(tourName, event.reason());
            } else if (event.transitionEvent() == BookingTransitionEvent.TOUR_CANCELLED) {
                title = "Chuyến tham quan đã bị hủy";
                body = "Chuyến tham quan đã chốt " + tourName + " đã bị hủy."
                        + (StringUtils.hasText(event.reason())
                                ? " Lý do: " + event.reason().trim()
                                : "");
            } else {
                title = "Cập nhật booking";
                body = "Booking " + tourName + " đã chuyển sang trạng thái "
                        + statusLabel(event.toStatus()) + ".";
            }
            notificationService.createInApp(
                    NotificationType.BOOKING_UPDATE,
                    rejected ? NotificationPriority.HIGH : mapBookingPriority(event.toStatus()),
                    NotificationCategory.ACTIVITY,
                    title,
                    body,
                    booking.getId(),
                    "BOOKING",
                    payload,
                    "booking.status_changed",
                    stakeholders);
            emailBookingDecisionMilestones(booking, tourName, event, stakeholders);
        } else {
            log.debug("[BookingNotification] No school/sales recipients for booking {}", booking.getId());
        }

        if (event.toStatus() == BookingStatus.CONFIRMED) {
            notifyOperatorsTourConfirmed(booking, tourName);
        }
        if (event.toStatus() == BookingStatus.CANCELLED) {
            emailCancelExtendedRecipients(
                    booking,
                    tourName,
                    event.actorAccountId(),
                    event.transitionEvent() == BookingTransitionEvent.TOUR_CANCELLED,
                    event.reason());
        }
    }

    private void emailBookingDecisionMilestones(
            Booking booking,
            String tourName,
            BookingStatusChangedEvent event,
            Set<UUID> stakeholders) {
        String dateHint = formatTourDate(booking);
        String datePart = dateHint != null ? " (ngày " + dateHint + ")" : "";
        UUID actor = event.actorAccountId();

        if (event.transitionEvent() == BookingTransitionEvent.PROPOSAL_CREATED
                || event.toStatus() == BookingStatus.PROPOSAL_SENT) {
            Set<UUID> school = recipientResolver.findBookingStakeholderAccountIds(
                    booking.getId(), true, false);
            lifecycleEmailDispatcher.send(
                    school,
                    actor,
                    "Đề xuất tour mới – VentourKids",
                    "Đề xuất tour đã được gửi",
                    "Booking " + tourName + datePart
                            + " đã có đề xuất từ nhân viên tư vấn. Vui lòng đăng nhập VentourKids để xem và phản hồi.");
            return;
        }

        if (event.transitionEvent() == BookingTransitionEvent.PROPOSAL_REJECTED) {
            Set<UUID> sales = recipientResolver.findBookingStakeholderAccountIds(
                    booking.getId(), false, true);
            String reasonPart = StringUtils.hasText(event.reason())
                    ? " Lý do: " + event.reason().trim()
                    : "";
            lifecycleEmailDispatcher.send(
                    sales,
                    actor,
                    "Trường đã từ chối đề xuất – VentourKids",
                    "Trường đã từ chối đề xuất",
                    "Booking " + tourName + datePart
                            + " — nhà trường đã từ chối đề xuất." + reasonPart
                            + " Vui lòng mở VentourKids để chỉnh đề xuất hoặc liên hệ lại.");
            return;
        }

        if (event.transitionEvent() == BookingTransitionEvent.PROPOSAL_ACCEPTED
                || event.toStatus() == BookingStatus.ACCEPTED) {
            Set<UUID> sales = recipientResolver.findBookingStakeholderAccountIds(
                    booking.getId(), false, true);
            lifecycleEmailDispatcher.send(
                    sales,
                    actor,
                    "Trường đã chấp nhận đề xuất – VentourKids",
                    "Trường đã chấp nhận đề xuất",
                    "Booking " + tourName + datePart
                            + " — nhà trường đã chấp nhận đề xuất. Tiếp tục hoàn tất hợp đồng trên VentourKids.");
            return;
        }

        if (event.toStatus() == BookingStatus.CONFIRMED) {
            lifecycleEmailDispatcher.send(
                    stakeholders,
                    actor,
                    "Chuyến tham quan đã được xác nhận – VentourKids",
                    "Chuyến tham quan đã được xác nhận",
                    "Booking " + tourName + datePart
                            + " đã xác nhận. Kế hoạch vận hành đã được tạo — vui lòng theo dõi trên VentourKids.");
            return;
        }

        if (event.toStatus() == BookingStatus.CANCELLED) {
            Set<UUID> schoolAndSales = recipientResolver.findBookingStakeholderAccountIds(
                    booking.getId(), true, true);
            boolean lateCancel = event.transitionEvent() == BookingTransitionEvent.TOUR_CANCELLED;
            String emailTitle = lateCancel
                    ? "Chuyến đi đã chốt bị hủy – VentourKids"
                    : "Booking đã bị hủy – VentourKids";
            String emailHeading = lateCancel ? "Chuyến tham quan đã bị hủy" : "Booking đã bị hủy";
            String emailBody = (lateCancel
                    ? "Chuyến tham quan đã chốt " + tourName + datePart + " đã bị hủy."
                    : "Booking " + tourName + datePart + " đã bị hủy.")
                    + (StringUtils.hasText(event.reason())
                            ? " Lý do: " + event.reason().trim()
                            : "");
            lifecycleEmailDispatcher.send(
                    schoolAndSales,
                    actor,
                    emailTitle,
                    emailHeading,
                    emailBody);
        }
    }

    private void emailCancelExtendedRecipients(
            Booking booking,
            String tourName,
            UUID actorAccountId,
            boolean lateCancel,
            String reason) {
        UUID planId = operationPlanRepository.findByBookingId(booking.getId())
                .map(plan -> plan.getId())
                .orElse(null);
        if (planId == null) {
            return;
        }
        String dateHint = formatTourDate(booking);
        String datePart = dateHint != null ? " (ngày " + dateHint + ")" : "";
        String reasonPart = StringUtils.hasText(reason) ? " Lý do: " + reason.trim() : "";
        String body = lateCancel
                ? "Chuyến tham quan đã chốt " + tourName + datePart + " đã bị hủy." + reasonPart
                        + " Vui lòng kiểm tra trên VentourKids."
                : "Booking " + tourName + datePart
                        + " đã bị hủy. Vui lòng kiểm tra trên VentourKids.";
        String emailTitle = lateCancel
                ? "Chuyến đi đã chốt bị hủy – VentourKids"
                : "Booking đã bị hủy – VentourKids";
        String emailHeading = lateCancel ? "Chuyến tham quan đã bị hủy" : "Booking đã bị hủy";

        Set<UUID> ops = recipientResolver.findActiveAccountIdsByRoleTypes(
                Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER"));
        lifecycleEmailDispatcher.send(
                ops,
                actorAccountId,
                emailTitle,
                emailHeading,
                body);

        Set<UUID> guides = guideRecipientResolver.findAssignedGuideAccountIds(planId);
        lifecycleEmailDispatcher.send(
                guides,
                actorAccountId,
                "Tour đã bị hủy – VentourKids",
                "Tour đã bị hủy",
                body);

        Set<UUID> parents = new LinkedHashSet<>(parentRecipientResolver.findParentAccountIdsForTour(planId));
        lifecycleEmailDispatcher.send(
                parents,
                actorAccountId,
                "Tour đã bị hủy – VentourKids",
                "Tour đã bị hủy",
                body);
    }

    private static String buildProposalRejectedBody(String tourName, String reason) {
        String base = "Booking " + tourName + " — trường đã từ chối đề xuất.";
        if (!StringUtils.hasText(reason)) {
            return base;
        }
        String trimmed = reason.trim();
        if (trimmed.length() > 300) {
            trimmed = trimmed.substring(0, 297) + "...";
        }
        return base + " Lý do: " + trimmed;
    }

    /** Trường gửi booking chưa gán sales → toàn bộ Sales thấy hàng đợi nhận việc. */
    private void notifySalesUnclaimedRequest(Booking booking, String tourName, BookingStatusChangedEvent event) {
        Set<UUID> sales = new LinkedHashSet<>(
                recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("SALES_STAFF")));
        if (event.actorAccountId() != null) {
            sales.remove(event.actorAccountId());
        }
        if (sales.isEmpty()) {
            log.info("[BookingNotification] No sales staff to notify for new booking {}", booking.getId());
            return;
        }
        Map<String, Object> payload = baseBookingPayload(booking, "/sales/bookings");
        payload.put("fromStatus", event.fromStatus().name());
        payload.put("toStatus", event.toStatus().name());
        payload.put("transitionEvent", event.transitionEvent().name());
        String dateHint = booking.getDesiredTourDate() != null
                ? " (ngày đi " + booking.getDesiredTourDate() + ")"
                : "";
        notificationService.createInApp(
                NotificationType.BOOKING_UPDATE,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Yêu cầu booking mới cần nhận",
                "Nhà trường vừa gửi yêu cầu booking " + tourName + dateHint
                        + ". Vào hàng đợi để nhận và xử lý.",
                booking.getId(),
                "BOOKING",
                payload,
                "booking.submitted_unclaimed",
                sales);
    }

    /** Sales nhận booking → báo trường đã có người tiếp nhận. */
    private void notifySchoolBookingClaimed(Booking booking, String tourName, BookingStatusChangedEvent event) {
        Set<UUID> school = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(booking.getId(), true, false));
        if (event.actorAccountId() != null) {
            school.remove(event.actorAccountId());
        }
        if (school.isEmpty()) {
            log.debug("[BookingNotification] No school account to notify after claim {}", booking.getId());
            return;
        }
        Map<String, Object> payload = baseBookingPayload(booking, "/school-rep/bookings/" + booking.getId());
        payload.put("fromStatus", event.fromStatus().name());
        payload.put("toStatus", event.toStatus().name());
        payload.put("transitionEvent", event.transitionEvent().name());
        notificationService.createInApp(
                NotificationType.BOOKING_UPDATE,
                NotificationPriority.NORMAL,
                NotificationCategory.ACTIVITY,
                "Booking đã được tiếp nhận",
                "Nhân viên kinh doanh đã tiếp nhận yêu cầu booking " + tourName
                        + " và sẽ liên hệ tư vấn.",
                booking.getId(),
                "BOOKING",
                payload,
                "booking.claimed_by_sales",
                school);
    }

    /** TM gán (hoặc sales tự nhận) → báo sales được giao nếu không phải chính họ vừa nhận. */
    private void notifyAssignedSales(Booking booking, String tourName, BookingStatusChangedEvent event) {
        Set<UUID> sales = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(booking.getId(), false, true));
        if (event.actorAccountId() != null) {
            sales.remove(event.actorAccountId());
        }
        if (sales.isEmpty()) {
            return;
        }
        Map<String, Object> payload = baseBookingPayload(booking, "/sales/bookings/" + booking.getId());
        payload.put("fromStatus", event.fromStatus().name());
        payload.put("toStatus", event.toStatus().name());
        payload.put("transitionEvent", event.transitionEvent().name());
        notificationService.createInApp(
                NotificationType.BOOKING_UPDATE,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Bạn được giao phụ trách booking",
                "Quản lý đã gán yêu cầu booking " + tourName
                        + " cho bạn. Vào danh sách booking để tư vấn và tạo đề xuất.",
                booking.getId(),
                "BOOKING",
                payload,
                "booking.assigned_to_sales",
                sales);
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

        lifecycleEmailDispatcher.send(
                operators,
                null,
                "Chuyến mới cần lập kế hoạch vận hành – VentourKids",
                "Chuyến mới cần lập kế hoạch vận hành",
                "Booking " + tourName + dateHint
                        + " đã được Sales xác nhận. Vào hàng đợi kế hoạch vận hành trên VentourKids để nhận và lên kế hoạch.");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingAssigned(BookingAssignedEvent event) {
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        if (booking == null) return;
        String tourName = resolveTourName(booking);

        if (event.toSalesId() == null) {
            // Tất cả Sale đều từ chối — cảnh báo khẩn cấp Manager can thiệp.
            notifyManagersPoolExhausted(booking, tourName);
            return;
        }

        // Tìm account ID của Sale mới được gán.
        Set<UUID> newSalesAccount = salesStaffProfileRepository.findById(event.toSalesId())
                .filter(s -> s.getAccount() != null)
                .map(s -> Set.of(s.getAccount().getId()))
                .orElse(Set.of());

        // Tìm account ID của Sale cũ (để gửi thông báo).
        Set<UUID> oldSalesAccount = event.fromSalesId() == null ? Set.of()
                : salesStaffProfileRepository.findById(event.fromSalesId())
                        .filter(s -> s.getAccount() != null)
                        .map(s -> Set.of(s.getAccount().getId()))
                        .orElse(Set.of());

        // Thông báo cho Sale mới được gán.
        if (!newSalesAccount.isEmpty()) {
            Map<String, Object> payload = baseBookingPayload(booking, "/sales/bookings/" + booking.getId());
            payload.put("assignmentType", event.assignmentType().name());

            String title = switch (event.assignmentType()) {
                case MANAGER_REASSIGN -> "Manager chuyển booking cho bạn";
                case SALE_DECLINE -> "Bạn được giao tiếp nhận booking";
                default -> "Bạn được giao phụ trách booking";
            };
            String body = switch (event.assignmentType()) {
                case MANAGER_REASSIGN -> "Manager vừa chuyển booking " + tourName + " cho bạn. Kiểm tra để tiếp tục tư vấn.";
                case SALE_DECLINE -> "Nhân viên trước bận, booking " + tourName + " đã được chuyển sang bạn.";
                default -> "Hệ thống tự động giao booking " + tourName + " cho bạn. Vào danh sách booking để tư vấn.";
            };
            notificationService.createInApp(
                    NotificationType.BOOKING_UPDATE, NotificationPriority.HIGH, NotificationCategory.ACTIVITY,
                    title, body, booking.getId(), "BOOKING", payload, "booking.assigned_to_sales", newSalesAccount);
            emailAssignedSales(event.toSalesId(), booking, tourName, body);
        }

        // Thông báo cho Sale cũ bị rút booking (chỉ khi là Manager chuyển, không notify khi tự decline).
        if (!oldSalesAccount.isEmpty() && event.assignmentType() == BookingTransferHistory.AssignmentType.MANAGER_REASSIGN) {
            Map<String, Object> payload = baseBookingPayload(booking, "/sales/bookings");
            payload.put("assignmentType", event.assignmentType().name());
            notificationService.createInApp(
                    NotificationType.BOOKING_UPDATE, NotificationPriority.NORMAL, NotificationCategory.ACTIVITY,
                    "Booking đã được chuyển giao",
                    "Manager vừa chuyển booking " + tourName + " sang nhân viên khác.",
                    booking.getId(), "BOOKING", payload, "booking.removed_from_sales", oldSalesAccount);
        }

        // Thông báo cho Trường (chỉ khi có tài khoản hệ thống).
        Set<UUID> schoolAccounts = new LinkedHashSet<>(
                recipientResolver.findBookingStakeholderAccountIds(booking.getId(), true, false));
        SalesStaffProfile newSales = salesStaffProfileRepository.findById(event.toSalesId()).orElse(null);
        Account salesAccount = newSales != null ? newSales.getAccount() : null;
        String salesName = salesAccount != null && StringUtils.hasText(salesAccount.getFullName())
                ? salesAccount.getFullName()
                : "nhân viên mới";
        if (!schoolAccounts.isEmpty()) {
            boolean firstAssign = event.fromSalesId() == null;
            Map<String, Object> payload = baseBookingPayload(booking, "/school-rep/bookings/" + booking.getId());
            notificationService.createInApp(
                    NotificationType.BOOKING_UPDATE, NotificationPriority.NORMAL, NotificationCategory.ACTIVITY,
                    firstAssign ? "Đã phân công nhân viên tư vấn" : "Nhân viên tư vấn của bạn đã thay đổi",
                    firstAssign
                            ? "Booking " + tourName + " đã được phân công cho " + salesName + " phụ trách."
                            : "Booking " + tourName + " hiện do " + salesName + " phụ trách.",
                    booking.getId(), "BOOKING", payload, "booking.sales_changed_school", schoolAccounts);
            emailSchoolSalesChanged(schoolAccounts, booking, tourName, salesAccount, salesName, firstAssign);
        }
    }

    private void emailAssignedSales(UUID toSalesProfileId, Booking booking, String tourName, String assignmentHint) {
        if (toSalesProfileId == null) {
            return;
        }
        Account account = salesStaffProfileRepository.findById(toSalesProfileId)
                .map(SalesStaffProfile::getAccount)
                .orElse(null);
        if (account == null || !StringUtils.hasText(account.getEmail())) {
            if (account != null) {
                log.info("[BookingNotification] Sales account {} has no email — skip assign mail", account.getId());
            }
            return;
        }
        SchoolContact school = resolveSchoolContact(booking);
        try {
            emailClient.sendBookingAssignedToSalesNotice(
                    account.getEmail(),
                    tourName,
                    formatTourDate(booking),
                    assignmentHint,
                    school.schoolName(),
                    school.schoolAddress(),
                    school.schoolPhone(),
                    school.schoolEmail(),
                    school.repName(),
                    school.repPhone(),
                    school.repEmail());
        } catch (Exception ex) {
            log.warn("[BookingNotification] Failed to email sales {} for booking assign: {}",
                    account.getId(), ex.getMessage());
        }
    }

    private void emailSchoolSalesChanged(
            Set<UUID> schoolAccountIds,
            Booking booking,
            String tourName,
            Account salesAccount,
            String salesName,
            boolean firstAssign) {
        String salesPhone = salesAccount != null ? salesAccount.getPhoneNumber() : null;
        String salesEmail = salesAccount != null ? salesAccount.getEmail() : null;
        String dateLabel = formatTourDate(booking);
        for (Account account : accountRepository.findAllById(schoolAccountIds)) {
            if (account == null || !StringUtils.hasText(account.getEmail())) {
                if (account != null) {
                    log.info("[BookingNotification] School account {} has no email — skip sales-changed mail for booking {}",
                            account.getId(), booking.getId());
                }
                continue;
            }
            try {
                emailClient.sendBookingSalesChangedSchoolNotice(
                        account.getEmail(),
                        tourName,
                        dateLabel,
                        firstAssign,
                        salesName,
                        salesPhone,
                        salesEmail);
            } catch (Exception ex) {
                log.warn("[BookingNotification] Failed to email school {} for booking {}: {}",
                        account.getId(), booking.getId(), ex.getMessage());
            }
        }
    }

    private SchoolContact resolveSchoolContact(Booking booking) {
        if (booking == null || booking.getSchoolRepresentativeProfileId() == null) {
            return SchoolContact.empty();
        }
        SchoolRepresentativeProfile rep = schoolRepresentativeProfileRepository
                .findById(booking.getSchoolRepresentativeProfileId())
                .orElse(null);
        if (rep == null) {
            return SchoolContact.empty();
        }
        School school = rep.getSchool();
        Account repAccount = rep.getAccount();
        String repName = StringUtils.hasText(rep.getFullName())
                ? rep.getFullName()
                : (repAccount != null ? repAccount.getFullName() : null);
        String repPhone = firstNonBlank(rep.getContactPhone(),
                repAccount != null ? repAccount.getPhoneNumber() : null);
        String repEmail = firstNonBlank(rep.getContactEmail(),
                repAccount != null ? repAccount.getEmail() : null);
        return new SchoolContact(
                school != null ? school.getName() : null,
                school != null ? school.getAddressLine() : null,
                school != null ? school.getPhone() : null,
                school != null ? school.getEmail() : null,
                repName,
                repPhone,
                repEmail);
    }

    private String formatTourDate(Booking booking) {
        if (booking == null || booking.getDesiredTourDate() == null) {
            return null;
        }
        return TOUR_DATE_FMT.format(booking.getDesiredTourDate());
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (StringUtils.hasText(primary)) {
            return primary.trim();
        }
        if (StringUtils.hasText(fallback)) {
            return fallback.trim();
        }
        return null;
    }

    private record SchoolContact(
            String schoolName,
            String schoolAddress,
            String schoolPhone,
            String schoolEmail,
            String repName,
            String repPhone,
            String repEmail) {
        static SchoolContact empty() {
            return new SchoolContact(null, null, null, null, null, null, null);
        }
    }

    /** Tất cả Sale đều đã từ chối — gửi cảnh báo cho Manager can thiệp thủ công. */
    private void notifyManagersPoolExhausted(Booking booking, String tourName) {
        Set<UUID> managers = new LinkedHashSet<>(
                recipientResolver.findActiveAccountIdsByRoleTypes(Set.of("TOUR_MANAGER", "ADMIN")));
        if (managers.isEmpty()) return;
        Map<String, Object> payload = baseBookingPayload(booking, "/sales/bookings/" + booking.getId());
        payload.put("urgent", true);
        notificationService.createInApp(
                NotificationType.BOOKING_UPDATE, NotificationPriority.HIGH, NotificationCategory.ACTIVITY,
                "⚠️ Booking chưa có nhân viên nhận",
                "Booking " + tourName + " bị tất cả nhân viên từ chối. Vui lòng gán thủ công.",
                booking.getId(), "BOOKING", payload, "booking.pool_exhausted", managers);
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

        Map<String, Object> payload = baseBookingPayload(booking, "/sales/bookings/" + booking.getId());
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

    private Map<String, Object> baseBookingPayload(Booking booking, String actionPath) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("bookingId", booking.getId().toString());
        payload.put("actionPath", actionPath);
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

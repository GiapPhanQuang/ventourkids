package com.ventourkids.features.notification.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Email + in-app notice when a guide is assigned to a plan that is already READY,
 * or when the plan transitions to READY (bulk for already-assigned guides).
 */
@Service
public class GuideTourAssignmentNotifier {

    private static final Logger log = LoggerFactory.getLogger(GuideTourAssignmentNotifier.class);
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final EmailClient emailClient;
    private final NotificationService notificationService;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final AccountRepository accountRepository;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    public GuideTourAssignmentNotifier(
            EmailClient emailClient,
            NotificationService notificationService,
            TourGuideProfileRepository tourGuideProfileRepository,
            AccountRepository accountRepository,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository) {
        this.emailClient = emailClient;
        this.notificationService = notificationService;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.accountRepository = accountRepository;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
    }

    /** Call after assigning a guide profile when the plan is already READY. */
    public void notifyIfPlanReady(OperationPlan plan, UUID tourGuideProfileId) {
        if (plan == null || plan.getStatus() != OperationPlanStatus.READY || tourGuideProfileId == null) {
            return;
        }
        TourGuideProfile guide = tourGuideProfileRepository.findById(tourGuideProfileId).orElse(null);
        if (guide == null || guide.getAccount() == null) {
            return;
        }
        notifyGuideAccounts(plan, Set.of(guide.getAccount()), "operation_plan.guide_assigned_ready");
    }

    /** Call after linking a guide account when the plan is already READY. */
    public void notifyAccountIfPlanReady(OperationPlan plan, UUID accountId) {
        if (plan == null || plan.getStatus() != OperationPlanStatus.READY || accountId == null) {
            return;
        }
        accountRepository.findById(accountId).ifPresent(account ->
                notifyGuideAccounts(plan, Set.of(account), "operation_plan.guide_assigned_ready"));
    }

    /** Emails (+ optional in-app already sent elsewhere) for READY transition. */
    public void emailAssignedGuidesOnReady(OperationPlan plan, Set<UUID> guideAccountIds) {
        if (plan == null || guideAccountIds == null || guideAccountIds.isEmpty()) {
            return;
        }
        LinkedHashSet<Account> accounts = new LinkedHashSet<>();
        for (UUID accountId : guideAccountIds) {
            accountRepository.findById(accountId).ifPresent(accounts::add);
        }
        sendEmailsOnly(plan, accounts);
    }

    private void notifyGuideAccounts(OperationPlan plan, Set<Account> accounts, String sourceEvent) {
        if (accounts == null || accounts.isEmpty()) {
            return;
        }
        String tourName = resolveTourName(plan);
        LocalDate tourDate = resolveTourDate(plan);
        String dateLabel = tourDate != null ? DATE_FMT.format(tourDate) : null;
        LinkedHashSet<UUID> inAppRecipients = new LinkedHashSet<>();

        for (Account account : accounts) {
            if (account == null || account.getId() == null) {
                continue;
            }
            inAppRecipients.add(account.getId());
            sendEmail(account, tourName, dateLabel, plan.getId());
        }

        if (inAppRecipients.isEmpty()) {
            return;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("actionPath", "/operator/operation-plans/" + plan.getId());
        payload.put("mobileActionPath", "/guide/itinerary?tourId=" + plan.getId());
        payload.put("tourId", plan.getId().toString());
        payload.put("operationPlanId", plan.getId().toString());
        if (tourDate != null) {
            payload.put("tourDate", tourDate.toString());
        }
        if (StringUtils.hasText(tourName)) {
            payload.put("tourName", tourName);
        }
        String body = StringUtils.hasText(dateLabel)
                ? tourName + " (ngày " + dateLabel
                        + ") đã sẵn sàng / bạn được phân công. Mở app để xem lịch trình."
                : tourName + " đã sẵn sàng / bạn được phân công. Mở app để xem lịch trình.";
        notificationService.createInApp(
                NotificationType.TOUR_READY,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Tour bạn phụ trách đã sẵn sàng",
                body,
                plan.getId(),
                "OPERATION_PLAN",
                payload,
                sourceEvent,
                inAppRecipients);
    }

    private void sendEmailsOnly(OperationPlan plan, Set<Account> accounts) {
        String tourName = resolveTourName(plan);
        LocalDate tourDate = resolveTourDate(plan);
        String dateLabel = tourDate != null ? DATE_FMT.format(tourDate) : null;
        for (Account account : accounts) {
            sendEmail(account, tourName, dateLabel, plan.getId());
        }
    }

    private void sendEmail(Account account, String tourName, String dateLabel, UUID planId) {
        if (account == null || !StringUtils.hasText(account.getEmail())) {
            if (account != null) {
                log.info("[GuideAssign] Guide account {} has no email — skip mail for plan {}",
                        account.getId(), planId);
            }
            return;
        }
        try {
            emailClient.sendTourAssignmentNotice(account.getEmail(), tourName, dateLabel);
        } catch (Exception ex) {
            log.warn("[GuideAssign] Failed to email guide {} for plan {}: {}",
                    account.getId(), planId, ex.getMessage());
        }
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
                .orElse("Tour");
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
}

package com.ventourkids.features.facevector.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.facevector.dto.FaceEnrollmentReminderCandidate;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.repository.NotificationRepository;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.notification.service.ParentNotificationRecipientResolver;
import com.ventourkids.integration.email.EmailClient;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Sends in-app (+FCM) and email reminders when a tour is D-7 / D-3 and consented students
 * still lack face embeddings — to sale/ops/teachers and linked parents.
 */
@Service
public class FaceEnrollmentReminderService {

    private static final Logger log = LoggerFactory.getLogger(FaceEnrollmentReminderService.class);
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final FaceEnrollmentStatusQuery faceEnrollmentStatusQuery;
    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;
    private final ParentNotificationRecipientResolver parentRecipientResolver;
    private final NotificationRepository notificationRepository;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;
    private final EmailClient emailClient;
    private final List<Integer> reminderDays;
    private final boolean emailEnabled;

    public FaceEnrollmentReminderService(
            FaceEnrollmentStatusQuery faceEnrollmentStatusQuery,
            NotificationService notificationService,
            NotificationRecipientResolver recipientResolver,
            ParentNotificationRecipientResolver parentRecipientResolver,
            NotificationRepository notificationRepository,
            BookingRepository bookingRepository,
            TourPackageRepository tourPackageRepository,
            EmailClient emailClient,
            @Value("${app.face-enrollment.reminder-days:7,3}") String reminderDaysConfig,
            @Value("${app.face-enrollment.reminder-email-enabled:true}") boolean emailEnabled) {
        this.faceEnrollmentStatusQuery = faceEnrollmentStatusQuery;
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.parentRecipientResolver = parentRecipientResolver;
        this.notificationRepository = notificationRepository;
        this.bookingRepository = bookingRepository;
        this.tourPackageRepository = tourPackageRepository;
        this.emailClient = emailClient;
        this.reminderDays = parseReminderDays(reminderDaysConfig);
        this.emailEnabled = emailEnabled;
    }

    public int runReminders(LocalDate today) {
        return sendReminders(faceEnrollmentStatusQuery.findPlansDueForFaceReminder(today, reminderDays));
    }

    public int runReminders(ZonedDateTime now) {
        return sendReminders(faceEnrollmentStatusQuery.findPlansDueForFaceReminder(
                now.toLocalDate(), now.toLocalTime().withSecond(0).withNano(0), reminderDays));
    }

    private int sendReminders(List<FaceEnrollmentReminderCandidate> candidates) {
        int sent = 0;
        for (FaceEnrollmentReminderCandidate candidate : candidates) {
            if (sendIfNeeded(candidate)) {
                sent++;
            }
        }
        if (sent > 0) {
            log.info("Face enrollment reminder: sent for {} plan(s) ({} due)",
                    sent, candidates.size());
        } else {
            log.info("Face enrollment reminder: nothing to send ({} candidate plan(s), reminderDays={})",
                    candidates.size(), reminderDays);
        }
        return sent;
    }

    boolean sendIfNeeded(FaceEnrollmentReminderCandidate candidate) {
        if (candidate == null || candidate.missingCount() <= 0) {
            return false;
        }

        String tourName = resolveTourName(candidate.bookingId());
        boolean staffSent = sendStaffReminder(candidate, tourName);
        boolean parentSent = sendParentReminder(candidate, tourName);
        return staffSent || parentSent;
    }

    private boolean sendStaffReminder(FaceEnrollmentReminderCandidate candidate, String tourName) {
        String sourceEvent = staffSourceEvent(candidate.daysBefore(), candidate.planId());
        if (notificationRepository.existsBySourceEvent(sourceEvent)) {
            log.debug("Skip staff face enrollment reminder already sent: {}", sourceEvent);
            return false;
        }

        Set<UUID> recipients = recipientResolver.findFaceEnrollmentReminderRecipients(
                candidate.bookingId(),
                candidate.leadOperatorStaffProfileId(),
                candidate.planId());
        if (recipients.isEmpty()) {
            log.info("Skip staff face enrollment reminder for plan {} — no recipients", candidate.planId());
            return false;
        }

        notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Còn " + candidate.daysBefore() + " ngày: còn thiếu khuôn mặt",
                buildStaffBody(tourName, candidate),
                candidate.planId(),
                "OPERATION_PLAN",
                staffPayload(candidate, tourName),
                sourceEvent,
                recipients);

        sendStaffEmailsBestEffort(recipients, tourName, candidate);
        return true;
    }

    private boolean sendParentReminder(FaceEnrollmentReminderCandidate candidate, String tourName) {
        String sourceEvent = parentSourceEvent(candidate.daysBefore(), candidate.planId());
        if (notificationRepository.existsBySourceEvent(sourceEvent)) {
            log.debug("Skip parent face enrollment reminder already sent: {}", sourceEvent);
            return false;
        }

        List<UUID> missingStudentIds =
                faceEnrollmentStatusQuery.listConsentedMissingRosterStudentIds(candidate.planId());
        Set<UUID> parentAccounts = new LinkedHashSet<>(
                parentRecipientResolver.findParentAccountIdsForRosterStudents(
                        candidate.planId(), missingStudentIds));
        if (parentAccounts.isEmpty()) {
            log.info("Skip parent face enrollment reminder for plan {} — no linked parents",
                    candidate.planId());
            return false;
        }

        notificationService.createInApp(
                NotificationType.SYSTEM,
                NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                "Còn " + candidate.daysBefore() + " ngày: hoàn tất khuôn mặt cho con",
                buildParentBody(tourName, candidate),
                candidate.planId(),
                "OPERATION_PLAN",
                parentPayload(candidate, tourName),
                sourceEvent,
                parentAccounts);

        sendParentEmailsBestEffort(parentAccounts, tourName, candidate);
        return true;
    }

    private void sendStaffEmailsBestEffort(
            Set<UUID> recipientAccountIds,
            String tourName,
            FaceEnrollmentReminderCandidate candidate) {
        if (!emailEnabled) {
            return;
        }
        Set<String> emails = recipientResolver.findActiveEmailsByAccountIds(recipientAccountIds);
        if (emails.isEmpty()) {
            log.info("Face enrollment staff reminder plan {}: no recipient emails", candidate.planId());
            return;
        }
        String tourDateLabel = candidate.tourDate() == null ? null : DATE_FMT.format(candidate.tourDate());
        for (String email : emails) {
            try {
                emailClient.sendFaceEnrollmentReminder(
                        email,
                        tourName,
                        tourDateLabel,
                        candidate.daysBefore(),
                        candidate.missingCount());
            } catch (RuntimeException ex) {
                log.warn("Face enrollment staff reminder email failed for plan {}: {}",
                        candidate.planId(), ex.getMessage());
            }
        }
    }

    private void sendParentEmailsBestEffort(
            Set<UUID> parentAccountIds,
            String tourName,
            FaceEnrollmentReminderCandidate candidate) {
        if (!emailEnabled) {
            return;
        }
        Set<String> emails = recipientResolver.findActiveEmailsByAccountIds(parentAccountIds);
        if (emails.isEmpty()) {
            log.info("Face enrollment parent reminder plan {}: no parent emails", candidate.planId());
            return;
        }
        String tourDateLabel = candidate.tourDate() == null ? null : DATE_FMT.format(candidate.tourDate());
        for (String email : emails) {
            try {
                emailClient.sendFaceEnrollmentParentReminder(
                        email,
                        tourName,
                        tourDateLabel,
                        candidate.daysBefore());
            } catch (RuntimeException ex) {
                log.warn("Face enrollment parent reminder email failed for plan {}: {}",
                        candidate.planId(), ex.getMessage());
            }
        }
    }

    static String staffSourceEvent(int daysBefore, UUID planId) {
        return "face_enrollment.missing.d" + daysBefore + ":" + planId;
    }

    static String parentSourceEvent(int daysBefore, UUID planId) {
        return "face_enrollment.missing.parent.d" + daysBefore + ":" + planId;
    }

    /** @deprecated use {@link #staffSourceEvent(int, UUID)} */
    static String sourceEvent(int daysBefore, UUID planId) {
        return staffSourceEvent(daysBefore, planId);
    }

    private static List<Integer> parseReminderDays(String config) {
        if (!StringUtils.hasText(config)) {
            return List.of(7, 3);
        }
        List<Integer> days = Arrays.stream(config.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(Integer::parseInt)
                .filter(day -> day > 0)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        return days.isEmpty() ? List.of(7, 3) : List.copyOf(days);
    }

    private String resolveTourName(UUID bookingId) {
        if (bookingId == null) {
            return "Tour";
        }
        return bookingRepository.findById(bookingId)
                .map(Booking::getTourPackageId)
                .flatMap(tourPackageRepository::findById)
                .map(TourPackage::getName)
                .filter(StringUtils::hasText)
                .orElseGet(() -> "Booking " + bookingId.toString().substring(0, 8));
    }

    private static String buildStaffBody(String tourName, FaceEnrollmentReminderCandidate candidate) {
        String name = StringUtils.hasText(tourName) ? tourName : "Tour";
        String datePart = candidate.tourDate() == null
                ? ""
                : " (ngày " + DATE_FMT.format(candidate.tourDate()) + ")";
        return name + datePart + ": " + candidate.missingCount()
                + " học sinh đã đồng thuận khuôn mặt nhưng chưa có dữ liệu. "
                + "Nhắc PH hoặc GV trên xe hỗ trợ enroll.";
    }

    private static String buildParentBody(String tourName, FaceEnrollmentReminderCandidate candidate) {
        String name = StringUtils.hasText(tourName) ? tourName : "Tour";
        String datePart = candidate.tourDate() == null
                ? ""
                : " (ngày " + DATE_FMT.format(candidate.tourDate()) + ")";
        return name + datePart + " còn " + candidate.daysBefore()
                + " ngày. Con bạn đã đồng thuận điểm danh khuôn mặt nhưng chưa có dữ liệu. "
                + "Vui lòng mở app để hoàn tất đăng ký khuôn mặt.";
    }

    private static Map<String, Object> staffPayload(FaceEnrollmentReminderCandidate candidate, String tourName) {
        Map<String, Object> payload = basePayload(candidate, tourName);
        payload.put("actionPath", "/operator/operation-plans/" + candidate.planId());
        payload.put("mobileActionPath", "/teacher/dashboard");
        payload.put("audience", "STAFF");
        return payload;
    }

    private static Map<String, Object> parentPayload(FaceEnrollmentReminderCandidate candidate, String tourName) {
        Map<String, Object> payload = basePayload(candidate, tourName);
        payload.put("actionPath", "/parent/dashboard");
        payload.put("mobileActionPath", "/parent/dashboard");
        payload.put("audience", "PARENT");
        return payload;
    }

    private static Map<String, Object> basePayload(FaceEnrollmentReminderCandidate candidate, String tourName) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("tourId", candidate.planId().toString());
        payload.put("operationPlanId", candidate.planId().toString());
        payload.put("daysBefore", candidate.daysBefore());
        payload.put("missingCount", candidate.missingCount());
        if (candidate.tourDate() != null) {
            payload.put("tourDate", candidate.tourDate().toString());
        }
        if (StringUtils.hasText(tourName)) {
            payload.put("tourName", tourName);
        }
        return payload;
    }
}

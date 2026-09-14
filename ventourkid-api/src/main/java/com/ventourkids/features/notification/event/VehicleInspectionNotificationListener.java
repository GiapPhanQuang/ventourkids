package com.ventourkids.features.notification.event;

import com.ventourkids.features.attendance.event.VehicleInspectionFailedEvent;
import com.ventourkids.features.attendance.event.VehicleReplacedAfterInspectionFailEvent;
import com.ventourkids.features.attendance.repository.VehicleInspectionJdbcRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.LifecycleEmailDispatcher;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class VehicleInspectionNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(VehicleInspectionNotificationListener.class);

    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;
    private final LifecycleEmailDispatcher lifecycleEmailDispatcher;
    private final VehicleInspectionJdbcRepository inspectionRepo;

    public VehicleInspectionNotificationListener(
            NotificationService notificationService,
            NotificationRecipientResolver recipientResolver,
            LifecycleEmailDispatcher lifecycleEmailDispatcher,
            VehicleInspectionJdbcRepository inspectionRepo) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
        this.lifecycleEmailDispatcher = lifecycleEmailDispatcher;
        this.inspectionRepo = inspectionRepo;
    }

    @Async("notificationDispatchExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onVehicleInspectionFailed(VehicleInspectionFailedEvent event) {
        try {
            dispatchFail(event);
        } catch (RuntimeException ex) {
            log.error("[VehicleInspectionNotify] Failed after inspection fail on plan {}: {}",
                    event.operationPlanId(), ex.getMessage(), ex);
        }
    }

    @Async("notificationDispatchExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onVehicleReplaced(VehicleReplacedAfterInspectionFailEvent event) {
        try {
            dispatchReplace(event);
        } catch (RuntimeException ex) {
            log.error("[VehicleInspectionNotify] Failed after vehicle replace on plan {}: {}",
                    event.operationPlanId(), ex.getMessage(), ex);
        }
    }

    /**
     * Teacher fails inspection → lead ops (in-app + Gmail). School is notified after ops replaces the vehicle.
     */
    private void dispatchFail(VehicleInspectionFailedEvent event) {
        String tourLabel = inspectionRepo.findTourLabel(event.operationPlanId());
        String schoolName = inspectionRepo.findSchoolName(event.operationPlanId());
        String plate = StringUtils.hasText(event.plateNumber()) ? event.plateNumber() : "—";
        String driver = StringUtils.hasText(event.driverName()) ? event.driverName() : "—";
        String failedItems = event.failedCheckKeys() == null || event.failedCheckKeys().isEmpty()
                ? "hạng mục an toàn"
                : String.join(", ", event.failedCheckKeys());

        Set<UUID> opsRecipients = resolveOpsRecipients(event.operationPlanId());
        if (opsRecipients.isEmpty()) {
            log.warn("[VehicleInspectionNotify] No ops recipients for plan {} (lead + OP_STAFF/TM empty)",
                    event.operationPlanId());
            return;
        }

        String photoNote = event.evidencePhotoCount() > 0
                ? " Có " + event.evidencePhotoCount() + " ảnh bằng chứng trên hệ thống."
                : "";

        String title = "Xe không đạt kiểm tra an toàn";
        String bodyOps = String.format(
                "%s (%s).\n"
                        + "- Biển số: %s\n"
                        + "- Tài xế: %s\n"
                        + "- Hạng mục lỗi: %s\n"
                        + "- Lý do: %s.%s\n"
                        + "Vui lòng đổi xe / cập nhật biển số & tài xế trên kế hoạch vận hành.",
                tourLabel,
                schoolName,
                plate,
                driver,
                failedItems,
                truncate(event.reason(), 200),
                photoNote);

        Map<String, Object> opsPayload = new HashMap<>();
        opsPayload.put("operationPlanId", event.operationPlanId().toString());
        opsPayload.put("planItemId", event.planItemId().toString());
        if (event.operationVehicleId() != null) {
            opsPayload.put("operationVehicleId", event.operationVehicleId().toString());
        }
        opsPayload.put("plateNumber", plate);
        opsPayload.put("driverName", driver);
        opsPayload.put("reason", event.reason());
        opsPayload.put("failedCheckKeys", event.failedCheckKeys());
        opsPayload.put("evidencePhotoCount", event.evidencePhotoCount());

        UUID bookingId = inspectionRepo.findBookingId(event.operationPlanId());
        if (bookingId != null) {
            opsPayload.put("bookingId", bookingId.toString());
        }

        String opsActionPath = "/operator/operation-plans/" + event.operationPlanId()
                + "?tab=resources&resource=vehicles";
        opsPayload.put("actionPath", opsActionPath);
        opsPayload.put("deepLink", opsActionPath);

        log.info("[VehicleInspectionNotify] Fail → {} ops recipient(s) for plan {} plate={}",
                opsRecipients.size(), event.operationPlanId(), plate);

        notificationService.createInApp(
                NotificationType.VEHICLE_INSPECTION_FAILED,
                NotificationPriority.HIGH,
                NotificationCategory.SAFETY,
                title,
                bodyOps,
                event.operationPlanId(),
                "OPERATION_PLAN",
                opsPayload,
                "VehicleInspectionFailedEvent",
                opsRecipients);

        lifecycleEmailDispatcher.send(
                opsRecipients,
                event.failedByAccountId(),
                "[VentourKids] " + title,
                title,
                bodyOps + "\n\nMở tab Xe trong kế hoạch vận hành để xem ảnh bằng chứng và cập nhật biển số / tài xế thay thế.");
    }

    /**
     * Ops replaced plate/driver after fail → school reps + teachers on that vehicle (in-app + Gmail).
     */
    private void dispatchReplace(VehicleReplacedAfterInspectionFailEvent event) {
        String tourLabel = inspectionRepo.findTourLabel(event.operationPlanId());
        String schoolName = inspectionRepo.findSchoolName(event.operationPlanId());
        String plate = StringUtils.hasText(event.plateNumber()) ? event.plateNumber() : "—";
        String driver = StringUtils.hasText(event.driverName()) ? event.driverName() : "—";
        String phone = StringUtils.hasText(event.driverPhone()) ? event.driverPhone() : "—";
        String previousPlate = StringUtils.hasText(event.previousPlateNumber())
                ? event.previousPlateNumber()
                : "—";
        String previousDriver = StringUtils.hasText(event.previousDriverName())
                ? event.previousDriverName()
                : "—";

        Set<UUID> schoolReps = recipientResolver.findSchoolRepresentativeAccountIds(
                event.operationPlanId(), null);
        Set<UUID> teachers = new LinkedHashSet<>(recipientResolver.findVehicleTeacherAccountIds(
                event.operationPlanId(), event.operationVehicleId()));

        Set<UUID> allRecipients = new LinkedHashSet<>();
        allRecipients.addAll(schoolReps);
        allRecipients.addAll(teachers);
        if (allRecipients.isEmpty()) {
            log.warn("[VehicleInspectionNotify] No school/teacher recipients after replace on plan {}",
                    event.operationPlanId());
            return;
        }

        String title = "Thông báo xe thay thế sau kiểm tra an toàn";
        String vehicleBlock = String.format(
                "- Biển số cũ: %s (tài xế: %s)\n"
                        + "- Biển số mới: %s\n"
                        + "- Tài xế mới: %s\n"
                        + "- SĐT tài xế: %s",
                previousPlate,
                previousDriver,
                plate,
                driver,
                phone);

        String bodySchool = String.format(
                "Kính gửi %s,\n\nChuyến %s đã được bố trí xe thay thế sau kiểm tra an toàn không đạt.\n%s\n\n"
                        + "Giáo viên sẽ kiểm tra lại xe trước khi xuất phát.",
                schoolName,
                tourLabel,
                vehicleBlock);

        String bodyTeacher = String.format(
                "Chuyến %s (%s) đã có xe thay thế sau khi xe trước không đạt kiểm tra an toàn.\n%s\n\n"
                        + "Vui lòng mở lại checklist ký xe trên xe mới trước khi xuất phát.",
                tourLabel,
                schoolName,
                vehicleBlock);

        UUID bookingId = inspectionRepo.findBookingId(event.operationPlanId());
        Map<String, Object> basePayload = new HashMap<>();
        basePayload.put("operationPlanId", event.operationPlanId().toString());
        basePayload.put("operationVehicleId", event.operationVehicleId().toString());
        basePayload.put("plateNumber", plate);
        basePayload.put("previousPlateNumber", previousPlate);
        basePayload.put("previousDriverName", previousDriver);
        basePayload.put("driverName", driver);
        basePayload.put("driverPhone", phone);
        if (bookingId != null) {
            basePayload.put("bookingId", bookingId.toString());
        }

        String schoolActionPath = bookingId != null
                ? "/school-rep/bookings/" + bookingId + "/plan"
                : null;
        String teacherActionPath = "/teacher/vehicle-inspection";

        log.info("[VehicleInspectionNotify] Replace → {} school, {} teacher(s) for plan {} newPlate={}",
                schoolReps.size(), teachers.size(), event.operationPlanId(), plate);

        if (!schoolReps.isEmpty()) {
            Map<String, Object> schoolPayload = new HashMap<>(basePayload);
            if (schoolActionPath != null) {
                schoolPayload.put("actionPath", schoolActionPath);
                schoolPayload.put("schoolActionPath", schoolActionPath);
                schoolPayload.put("deepLink", schoolActionPath);
            }
            String inAppSchool = String.format(
                    "Xe thay thế: %s → %s · tài xế %s · SĐT %s",
                    previousPlate, plate, driver, phone);

            notificationService.createInApp(
                    NotificationType.VEHICLE_REPLACED_AFTER_INSPECTION,
                    NotificationPriority.HIGH,
                    NotificationCategory.SAFETY,
                    title,
                    inAppSchool,
                    event.operationPlanId(),
                    "OPERATION_PLAN",
                    schoolPayload,
                    "VehicleReplacedAfterInspectionFailEvent-School",
                    schoolReps);

            lifecycleEmailDispatcher.send(
                    schoolReps,
                    event.actorAccountId(),
                    "[VentourKids] " + title,
                    title,
                    bodySchool);
        }

        if (!teachers.isEmpty()) {
            Map<String, Object> teacherPayload = new HashMap<>(basePayload);
            teacherPayload.put("actionPath", teacherActionPath);
            teacherPayload.put("deepLink", teacherActionPath);
            String inAppTeacher = String.format(
                    "Xe mới %s · tài xế %s · SĐT %s — kiểm tra lại trước khi xuất phát.",
                    plate, driver, phone);

            notificationService.createInApp(
                    NotificationType.VEHICLE_REPLACED_AFTER_INSPECTION,
                    NotificationPriority.HIGH,
                    NotificationCategory.SAFETY,
                    title,
                    inAppTeacher,
                    event.operationPlanId(),
                    "OPERATION_PLAN",
                    teacherPayload,
                    "VehicleReplacedAfterInspectionFailEvent-Teacher",
                    teachers);

            lifecycleEmailDispatcher.send(
                    teachers,
                    event.actorAccountId(),
                    "[VentourKids] " + title,
                    title,
                    bodyTeacher);
        }
    }

    /**
     * Prefer plan lead operator; if missing/unresolved, notify active TOUR_OPERATOR_STAFF + TOUR_MANAGER.
     */
    private Set<UUID> resolveOpsRecipients(UUID operationPlanId) {
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>();
        UUID leadProfileId = inspectionRepo.findLeadOperatorStaffProfileId(operationPlanId);
        if (leadProfileId != null) {
            recipients.addAll(recipientResolver.findAccountIdsByProfileIds(List.of(leadProfileId)));
        }
        if (recipients.isEmpty()) {
            log.warn("[VehicleInspectionNotify] Lead operator missing on plan {} — fallback OP_STAFF+TM",
                    operationPlanId);
            recipients.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(
                    List.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        }
        return recipients;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() <= max) {
            return trimmed;
        }
        return trimmed.substring(0, max) + "…";
    }
}

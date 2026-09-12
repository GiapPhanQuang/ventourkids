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

    private void dispatchFail(VehicleInspectionFailedEvent event) {
        String tourLabel = inspectionRepo.findTourLabel(event.operationPlanId());
        String schoolName = inspectionRepo.findSchoolName(event.operationPlanId());
        String plate = StringUtils.hasText(event.plateNumber()) ? event.plateNumber() : "—";
        String failedItems = event.failedCheckKeys() == null || event.failedCheckKeys().isEmpty()
                ? "hạng mục an toàn"
                : String.join(", ", event.failedCheckKeys());

        Set<UUID> opsRecipients = resolveLeadOperatorOrTourManagers(event.operationPlanId());
        Set<UUID> schoolReps = recipientResolver.findSchoolRepresentativeAccountIds(
                event.operationPlanId(), null);

        Set<UUID> allRecipients = new LinkedHashSet<>();
        allRecipients.addAll(opsRecipients);
        allRecipients.addAll(schoolReps);
        if (allRecipients.isEmpty()) {
            log.warn("[VehicleInspectionNotify] No ops/school recipients for plan {}",
                    event.operationPlanId());
            return;
        }

        String photoNote = event.evidencePhotoCount() > 0
                ? " Có " + event.evidencePhotoCount() + " ảnh bằng chứng trên hệ thống."
                : "";

        String title = "Xe không đạt kiểm tra an toàn";
        String bodyOps = String.format(
                "%s (%s). Biển số: %s. Hạng mục lỗi: %s. Lý do: %s.%s Vui lòng đổi xe trên kế hoạch vận hành.",
                tourLabel,
                schoolName,
                plate,
                failedItems,
                truncate(event.reason(), 200),
                photoNote);
        String bodySchool = String.format(
                "%s. Biển số: %s. Hạng mục lỗi: %s. Lý do: %s.%s "
                        + "Xem ảnh bằng chứng trên trang kế hoạch vận hành của booking. "
                        + "Nếu cần dời/hủy chuyến, dùng kênh hủy hiện có với công ty vận hành.",
                tourLabel,
                plate,
                failedItems,
                truncate(event.reason(), 200),
                photoNote);

        Map<String, Object> basePayload = new HashMap<>();
        basePayload.put("operationPlanId", event.operationPlanId().toString());
        basePayload.put("planItemId", event.planItemId().toString());
        if (event.operationVehicleId() != null) {
            basePayload.put("operationVehicleId", event.operationVehicleId().toString());
        }
        basePayload.put("plateNumber", plate);
        basePayload.put("reason", event.reason());
        basePayload.put("failedCheckKeys", event.failedCheckKeys());
        basePayload.put("evidencePhotoCount", event.evidencePhotoCount());

        UUID bookingId = inspectionRepo.findBookingId(event.operationPlanId());
        if (bookingId != null) {
            basePayload.put("bookingId", bookingId.toString());
        }

        String opsActionPath = "/operator/operation-plans/" + event.operationPlanId()
                + "?tab=resources&resource=vehicles";
        String schoolActionPath = bookingId != null
                ? "/school-rep/bookings/" + bookingId + "/plan"
                : null;

        if (!opsRecipients.isEmpty()) {
            Map<String, Object> opsPayload = new HashMap<>(basePayload);
            opsPayload.put("actionPath", opsActionPath);
            opsPayload.put("deepLink", opsActionPath);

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

        if (!schoolReps.isEmpty()) {
            Map<String, Object> schoolPayload = new HashMap<>(basePayload);
            if (schoolActionPath != null) {
                schoolPayload.put("actionPath", schoolActionPath);
                schoolPayload.put("schoolActionPath", schoolActionPath);
                schoolPayload.put("deepLink", schoolActionPath);
            }

            notificationService.createInApp(
                    NotificationType.VEHICLE_INSPECTION_FAILED,
                    NotificationPriority.HIGH,
                    NotificationCategory.SAFETY,
                    title,
                    bodySchool,
                    event.operationPlanId(),
                    "OPERATION_PLAN",
                    schoolPayload,
                    "VehicleInspectionFailedEvent-School",
                    schoolReps);

            lifecycleEmailDispatcher.send(
                    schoolReps,
                    event.failedByAccountId(),
                    "[VentourKids] " + title,
                    title,
                    bodySchool);
        }
    }

    private void dispatchReplace(VehicleReplacedAfterInspectionFailEvent event) {
        String tourLabel = inspectionRepo.findTourLabel(event.operationPlanId());
        String schoolName = inspectionRepo.findSchoolName(event.operationPlanId());
        String plate = StringUtils.hasText(event.plateNumber()) ? event.plateNumber() : "—";
        String driver = StringUtils.hasText(event.driverName()) ? event.driverName() : "—";
        String phone = StringUtils.hasText(event.driverPhone()) ? event.driverPhone() : "—";
        String previousPlate = StringUtils.hasText(event.previousPlateNumber())
                ? event.previousPlateNumber()
                : "—";

        Set<UUID> schoolReps = recipientResolver.findSchoolRepresentativeAccountIds(
                event.operationPlanId(), null);
        if (schoolReps.isEmpty()) {
            log.warn("[VehicleInspectionNotify] No school reps to email for plan {}",
                    event.operationPlanId());
            return;
        }

        String title = "Thông báo xe thay thế cho chuyến tham quan";
        String body = String.format(
                "Kính gửi %s,\n\nChuyến %s đã được bố trí xe thay thế sau kiểm tra an toàn.\n"
                        + "- Biển số cũ: %s\n- Biển số mới: %s\n- Tài xế: %s\n- SĐT tài xế: %s\n\n"
                        + "Giáo viên sẽ kiểm tra lại xe trước khi xuất phát.",
                schoolName,
                tourLabel,
                previousPlate,
                plate,
                driver,
                phone);

        UUID bookingId = inspectionRepo.findBookingId(event.operationPlanId());
        Map<String, Object> payload = new HashMap<>();
        payload.put("operationPlanId", event.operationPlanId().toString());
        payload.put("operationVehicleId", event.operationVehicleId().toString());
        payload.put("plateNumber", plate);
        payload.put("previousPlateNumber", previousPlate);
        payload.put("driverName", driver);
        payload.put("driverPhone", phone);
        if (bookingId != null) {
            String schoolActionPath = "/school-rep/bookings/" + bookingId + "/plan";
            payload.put("bookingId", bookingId.toString());
            payload.put("actionPath", schoolActionPath);
            payload.put("schoolActionPath", schoolActionPath);
            payload.put("deepLink", schoolActionPath);
        }

        notificationService.createInApp(
                NotificationType.TOUR_STATUS_UPDATE,
                NotificationPriority.HIGH,
                NotificationCategory.SAFETY,
                title,
                "Xe thay thế: " + plate + " — tài xế " + driver,
                event.operationPlanId(),
                "OPERATION_PLAN",
                payload,
                "VehicleReplacedAfterInspectionFailEvent",
                schoolReps);

        lifecycleEmailDispatcher.send(
                schoolReps,
                event.actorAccountId(),
                "[VentourKids] " + title,
                title,
                body);
    }

    private Set<UUID> resolveLeadOperatorOrTourManagers(UUID operationPlanId) {
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>();
        UUID leadProfileId = inspectionRepo.findLeadOperatorStaffProfileId(operationPlanId);
        if (leadProfileId != null) {
            recipients.addAll(recipientResolver.findAccountIdsByProfileIds(List.of(leadProfileId)));
        }
        if (recipients.isEmpty()) {
            log.warn("[VehicleInspectionNotify] Lead operator missing on plan {} — fallback TM",
                    operationPlanId);
            recipients.addAll(recipientResolver.findActiveAccountIdsByRoleTypes(List.of("TOUR_MANAGER")));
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

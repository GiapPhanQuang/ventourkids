package com.ventourkids.features.tracking.service;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.GuideNotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Creates one staff alert when an assigned GPS device transitions to OFFLINE. */
@Service
public class DeviceOfflineNotificationService {

    private final TrackerAssignmentRepository assignmentRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final NotificationRecipientResolver recipientResolver;
    private final GuideNotificationRecipientResolver guideRecipientResolver;
    private final NotificationService notificationService;

    public DeviceOfflineNotificationService(
            TrackerAssignmentRepository assignmentRepository,
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            BookingRosterStudentRepository studentRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            NotificationRecipientResolver recipientResolver,
            GuideNotificationRecipientResolver guideRecipientResolver,
            NotificationService notificationService) {
        this.assignmentRepository = assignmentRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.studentRepository = studentRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.recipientResolver = recipientResolver;
        this.guideRecipientResolver = guideRecipientResolver;
        this.notificationService = notificationService;
    }

    public void notifyAssignedDeviceOffline(GpsDevice device) {
        assignmentRepository.findByDeviceIdAndActiveTrue(device.getId())
                .ifPresent(assignment -> notifyAssignedDeviceOffline(device, assignment));
    }

    private void notifyAssignedDeviceOffline(GpsDevice device, TrackerAssignment assignment) {
        if (assignment.getOperationPlanId() == null) {
            return;
        }
        UUID vehicleId = resolveVehicleId(assignment);
        Set<UUID> recipients = new LinkedHashSet<>(recipientResolver.findActiveAccountIdsByRoleTypes(
                Set.of("TOUR_OPERATOR_STAFF", "TOUR_MANAGER")));
        recipients.addAll(guideRecipientResolver.findAssignedGuideAccountIdsForVehicle(vehicleId));
        if (recipients.isEmpty()) {
            return;
        }

        AlertContent content = isStudentAssignment(assignment)
                ? studentContent(device, assignment, vehicleId)
                : vehicleContent(device, assignment, vehicleId);
        Map<String, Object> payload = new LinkedHashMap<>(content.payload());
        payload.put("deviceId", device.getId().toString());
        payload.put("deviceCode", device.getDeviceCode());
        payload.put("signalStatus", "OFFLINE");
        payload.put("operationPlanId", assignment.getOperationPlanId().toString());
        payload.put("assignmentId", assignment.getId().toString());
        payload.put("actionPath", "/tracking?operationPlanId=" + assignment.getOperationPlanId());
        payload.put("mobileActionPath", "/tracking/" + assignment.getOperationPlanId());

        notificationService.createInApp(
                NotificationType.TRACKER_ALERT,
                NotificationPriority.HIGH,
                NotificationCategory.SAFETY,
                content.title(),
                content.body(),
                assignment.getId(),
                "DEVICE_OFFLINE",
                payload,
                "tracking.device-offline",
                recipients);
    }

    private AlertContent vehicleContent(GpsDevice device, TrackerAssignment assignment, UUID vehicleId) {
        OperationVehicle vehicle = vehicleId == null ? null : vehicleRepository.findById(vehicleId).orElse(null);
        String vehicleLabel = vehicleLabel(vehicle);
        String plate = valueOrFallback(vehicle == null ? null : vehicle.getPlateNumber());
        String driver = valueOrFallback(vehicle == null ? null : vehicle.getDriverName());
        String driverPhone = valueOrFallback(vehicle == null ? null : vehicle.getDriverPhone());
        return new AlertContent(
                "Thiết bị GPS xe mất kết nối",
                "Thiết bị GPS " + device.getDeviceCode() + " của " + vehicleLabel
                        + " (biển số: " + plate + ") đã mất kết nối. Tài xế: "
                        + driver + " - " + driverPhone + ".",
                Map.of("targetType", "VEHICLE", "operationVehicleId", valueOf(vehicleId),
                        "vehicleLabel", vehicleLabel, "plateNumber", plate,
                        "driverName", driver, "driverPhone", driverPhone));
    }

    private AlertContent studentContent(GpsDevice device, TrackerAssignment assignment, UUID vehicleId) {
        BookingRosterStudent student = studentRepository.findById(assignment.getRosterStudentId()).orElse(null);
        String studentName = valueOrFallback(student == null ? null : student.getFullName());
        String className = valueOrFallback(student == null ? null : student.getClassName());
        Optional<BookingRosterAccompanying> teacher = vehicleId == null ? Optional.empty()
                : accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                        vehicleId, AccompanyingParticipantRole.TEACHER, AccompanyingRosterStatus.ACTIVE)
                .stream().findFirst();
        if (teacher.isEmpty() && vehicleId != null) {
            teacher = accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                    vehicleId, AccompanyingParticipantRole.HOMEROOM_TEACHER, AccompanyingRosterStatus.ACTIVE)
                    .stream().findFirst();
        }
        String teacherName = valueOrFallback(teacher.map(BookingRosterAccompanying::getFullName).orElse(null));
        String teacherPhone = valueOrFallback(teacher.map(BookingRosterAccompanying::getPhone).orElse(null));
        return new AlertContent(
                "Thiết bị GPS học sinh mất kết nối",
                "Thiết bị GPS " + device.getDeviceCode() + " của học sinh " + studentName
                        + ", lớp " + className + " đã mất kết nối. Giáo viên phụ trách xe: "
                        + teacherName + " - " + teacherPhone + ".",
                Map.of("targetType", "SELECTED_STUDENT", "rosterStudentId", valueOf(assignment.getRosterStudentId()),
                        "operationVehicleId", valueOf(vehicleId), "studentName", studentName,
                        "className", className, "teacherName", teacherName, "teacherPhone", teacherPhone));
    }

    private UUID resolveVehicleId(TrackerAssignment assignment) {
        if (assignment.getOperationVehicleId() != null) {
            return assignment.getOperationVehicleId();
        }
        if (assignment.getOperationPlanId() == null || assignment.getRosterStudentId() == null) {
            return null;
        }
        return vehicleRosterRepository.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
                        assignment.getOperationPlanId(), assignment.getRosterStudentId())
                .map(OperationVehicleRoster::getOperationVehicleId)
                .orElse(null);
    }

    private static boolean isStudentAssignment(TrackerAssignment assignment) {
        return "SELECTED_STUDENT".equalsIgnoreCase(assignment.getTargetType())
                && assignment.getRosterStudentId() != null;
    }

    private static String vehicleLabel(OperationVehicle vehicle) {
        if (vehicle == null) return "xe chưa xác định";
        if (vehicle.getExternalLabel() != null && !vehicle.getExternalLabel().isBlank()) return vehicle.getExternalLabel();
        if (vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()) return "xe " + vehicle.getPlateNumber();
        return "xe " + valueOrFallback(vehicle.getVehicleType());
    }

    private static String valueOrFallback(String value) {
        return value == null || value.isBlank() ? "chưa cập nhật" : value.trim();
    }

    private static String valueOf(UUID value) {
        return value == null ? "" : value.toString();
    }

    private record AlertContent(String title, String body, Map<String, Object> payload) { }
}

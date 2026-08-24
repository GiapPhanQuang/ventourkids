package com.ventourkids.features.notification.event;

import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationRecipientResolver;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.roster.event.MedicalNoteChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Notifies the other trip stakeholders in-app when a student's shared medical note changes.
 * PARENT update -> guide + teacher; TEACHER update (future) -> parent + guide. The actor is excluded.
 */
@Component
public class MedicalNoteNotificationListener {
    private static final Logger log = LoggerFactory.getLogger(MedicalNoteNotificationListener.class);

    private final NotificationService notificationService;
    private final NotificationRecipientResolver recipientResolver;

    public MedicalNoteNotificationListener(NotificationService notificationService,
            NotificationRecipientResolver recipientResolver) {
        this.notificationService = notificationService;
        this.recipientResolver = recipientResolver;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMedicalNoteChanged(MedicalNoteChangedEvent event) {
        Set<UUID> recipients = new LinkedHashSet<>();
        boolean byTeacher = "TEACHER".equalsIgnoreCase(event.actorRole());
        if (byTeacher) {
            recipients.addAll(recipientResolver.findActiveParentAccountIdsByRosterStudent(event.rosterStudentId()));
            recipients.addAll(recipientResolver.findVehicleGuideAccountIds(event.operationPlanId()));
        } else {
            recipients.addAll(recipientResolver.findVehicleGuideAccountIds(event.operationPlanId()));
            recipients.addAll(recipientResolver.findVehicleTeacherAccountIds(event.operationPlanId()));
        }
        if (event.actorAccountId() != null) {
            recipients.remove(event.actorAccountId());
        }
        if (recipients.isEmpty()) {
            return;
        }

        String studentName = event.studentNameMasked() == null || event.studentNameMasked().isBlank()
                ? "học sinh" : event.studentNameMasked();
        String actorLabel = byTeacher ? "Giáo viên" : "Phụ huynh";
        try {
            notificationService.createInApp(
                    NotificationType.SYSTEM,
                    NotificationPriority.HIGH,
                    NotificationCategory.SAFETY,
                    "Cập nhật ghi chú y tế",
                    actorLabel + " vừa cập nhật ghi chú y tế của " + studentName + ".",
                    event.rosterStudentId(),
                    "ROSTER_STUDENT",
                    Map.of(
                            "rosterStudentId", String.valueOf(event.rosterStudentId()),
                            "operationPlanId", String.valueOf(event.operationPlanId())),
                    "MEDICAL_NOTE_UPDATED",
                    recipients);
        } catch (RuntimeException exception) {
            log.error("Failed to send medical-note-updated notification for roster student {}: {}",
                    event.rosterStudentId(), exception.getMessage(), exception);
        }
    }
}

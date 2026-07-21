package com.ventourkids.features.roster.service;

import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterAuditAction;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.event.RosterImportedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * Writes PII-free audit records to the unified audit_logs table and emits PII-free import events.
 */
@Service
public class RosterAuditService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RosterAuditService.class);

    private final AuditLogRepository auditLogRepository;
    private final ApplicationEventPublisher eventPublisher;

    public RosterAuditService(AuditLogRepository auditLogRepository, ApplicationEventPublisher eventPublisher) {
        this.auditLogRepository = auditLogRepository;
        this.eventPublisher = eventPublisher;
    }

    public void record(RosterImportBatch batch, RosterImportResponse response) {
        RosterAuditAction action = response.status() == RosterImportStatus.FAILED
                ? RosterAuditAction.IMPORT_FAILED
                : RosterAuditAction.IMPORT_COMPLETED;
        writeAuditLog(batch.getId(), batch.getBookingId(), batch.getSchoolId(),
                batch.getUploadedByAccountId(), action, response.status(),
                response.totalRows(), response.successCount(), response.failedCount(), null);
        eventPublisher.publishEvent(new RosterImportedEvent(batch.getId(), batch.getBookingId(), batch.getSchoolId(),
                response.status(), response.totalRows(), response.successCount(), response.failedCount()));
        LOGGER.info("Roster import completed batchId={} bookingId={} schoolId={} status={} totalRows={} successRows={} failedRows={}",
                batch.getId(), batch.getBookingId(), batch.getSchoolId(), response.status(), response.totalRows(),
                response.successCount(), response.failedCount());
    }

    public void recordDenied(Booking booking, UUID actorAccountId) {
        writeAuditLog(null, booking.getId(), booking.getSchoolId(), actorAccountId,
                RosterAuditAction.IMPORT_DENIED, RosterImportStatus.REJECTED, 0, 0, 0,
                "ROSTER_UNAUTHORIZED_BOOKING_ACCESS");
        LOGGER.warn("Roster import denied bookingId={} schoolId={} actorAccountId={}",
                booking.getId(), booking.getSchoolId(), actorAccountId);
    }

    public void recordRetention(RosterImportBatch batch, int anonymizedRows, RosterAuditAction action) {
        writeAuditLog(batch.getId(), batch.getBookingId(), batch.getSchoolId(),
                null, action, RosterImportStatus.ANONYMIZED, anonymizedRows, anonymizedRows, 0, null);
        LOGGER.info("Roster retention applied batchId={} bookingId={} schoolId={} action={} rows={}",
                batch.getId(), batch.getBookingId(), batch.getSchoolId(), action, anonymizedRows);
    }

    private void writeAuditLog(UUID batchId, UUID bookingId, UUID schoolId, UUID actorAccountId,
            RosterAuditAction action, RosterImportStatus status,
            int totalRows, int successRows, int failedRows, String reasonCode) {
        AuditLog log = AuditLog.of("ROSTER", action.name(), actorAccountId, bookingId, "BOOKING");
        log.setPayload(Map.of(
                "batchId", batchId != null ? batchId.toString() : "",
                "schoolId", schoolId != null ? schoolId.toString() : "",
                "importStatus", status != null ? status.name() : "",
                "totalRows", totalRows,
                "successRows", successRows,
                "failedRows", failedRows,
                "reasonCode", reasonCode != null ? reasonCode : ""
        ));
        auditLogRepository.save(log);
    }
}

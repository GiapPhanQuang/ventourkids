package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.RosterAuditAction;
import com.ventourkids.features.roster.entity.RosterAuditEvent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.event.RosterImportedEvent;
import com.ventourkids.features.roster.repository.RosterAuditEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Writes PII-free audit records and emits PII-free import events.
 */
@Service
public class RosterAuditService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RosterAuditService.class);

    private final RosterAuditEventRepository auditEventRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Creates an audit service.
     *
     * @param auditEventRepository audit repository
     * @param eventPublisher       application event publisher
     */
    public RosterAuditService(RosterAuditEventRepository auditEventRepository, ApplicationEventPublisher eventPublisher) {
        this.auditEventRepository = auditEventRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Records the final result of an import without logging PII fields.
     *
     * @param batch    import batch
     * @param response import response
     */
    public void record(RosterImportBatch batch, RosterImportResponse response) {
        RosterAuditAction action = response.status() == RosterImportStatus.FAILED
                ? RosterAuditAction.IMPORT_FAILED
                : RosterAuditAction.IMPORT_COMPLETED;
        auditEventRepository.save(new RosterAuditEvent(batch.getId(), batch.getBookingId(), batch.getSchoolId(),
                batch.getUploadedByAccountId(), action, response.status(), response.totalRows(),
                response.successCount(), response.failedCount(), null, "{}"));
        eventPublisher.publishEvent(new RosterImportedEvent(batch.getId(), batch.getBookingId(), batch.getSchoolId(),
                response.status(), response.totalRows(), response.successCount(), response.failedCount()));
        LOGGER.info("Roster import completed batchId={} bookingId={} schoolId={} status={} totalRows={} successRows={} failedRows={}",
                batch.getId(), batch.getBookingId(), batch.getSchoolId(), response.status(), response.totalRows(),
                response.successCount(), response.failedCount());
    }

    /**
     * Records a denied import attempt before a batch exists.
     *
     * @param booking booking that was targeted
     * @param actorAccountId account attempting the import
     */
    public void recordDenied(Booking booking, java.util.UUID actorAccountId) {
        auditEventRepository.save(new RosterAuditEvent(null, booking.getId(), booking.getSchoolId(), actorAccountId,
                RosterAuditAction.IMPORT_DENIED, RosterImportStatus.REJECTED, 0, 0, 0,
                "ROSTER_UNAUTHORIZED_BOOKING_ACCESS", "{}"));
        LOGGER.warn("Roster import denied bookingId={} schoolId={} actorAccountId={}",
                booking.getId(), booking.getSchoolId(), actorAccountId);
    }

    public void recordRetention(RosterImportBatch batch, int anonymizedRows, RosterAuditAction action) {
        auditEventRepository.save(new RosterAuditEvent(batch.getId(), batch.getBookingId(), batch.getSchoolId(),
                null, action, RosterImportStatus.ANONYMIZED, anonymizedRows, anonymizedRows, 0,
                null, "{}"));
        LOGGER.info("Roster retention applied batchId={} bookingId={} schoolId={} action={} rows={}",
                batch.getId(), batch.getBookingId(), batch.getSchoolId(), action, anonymizedRows);
    }
}

package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.booking.entity.Booking;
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
        auditEventRepository.save(new RosterAuditEvent(batch.getId(), batch.getBookingId(), batch.getSchoolId(),
                batch.getUploadedByAccountId(), response.status(), response.totalRows(), response.successCount(),
                response.failedCount()));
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
                RosterImportStatus.REJECTED, 0, 0, 0));
        LOGGER.warn("Roster import denied bookingId={} schoolId={} actorAccountId={}",
                booking.getId(), booking.getSchoolId(), actorAccountId);
    }
}

package com.ventourkids.features.retention.event;

import com.ventourkids.features.retention.service.TourDataRetentionSchedulingService;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Hooks COMPLETED transition → retention schedule rows (BF-04).
 */
@Component
public class TourDataRetentionCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(TourDataRetentionCompletedListener.class);

    private final TourDataRetentionSchedulingService schedulingService;

    public TourDataRetentionCompletedListener(TourDataRetentionSchedulingService schedulingService) {
        this.schedulingService = schedulingService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperationPlanCompleted(OperationPlanEvents.Completed event) {
        try {
            schedulingService.scheduleOnTourCompleted(
                    event.operationPlanId(),
                    event.actorAccountId(),
                    event.occurredAt());
        } catch (RuntimeException exception) {
            log.error("Failed to schedule post-tour retention for plan {}: {}",
                    event.operationPlanId(), exception.getMessage(), exception);
        }
    }
}

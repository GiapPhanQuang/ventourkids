package com.ventourkids.features.tracking.event;

import com.ventourkids.features.tracking.service.VehicleJourneyService;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Closes open vehicle journeys after the operation plan commit succeeds.
 * A failure here must not roll back tour completion.
 */
@Component
public class VehicleJourneyCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(VehicleJourneyCompletedListener.class);

    private final VehicleJourneyService vehicleJourneyService;

    public VehicleJourneyCompletedListener(VehicleJourneyService vehicleJourneyService) {
        this.vehicleJourneyService = vehicleJourneyService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOperationPlanCompleted(OperationPlanEvents.Completed event) {
        try {
            vehicleJourneyService.completeOpenJourneys(
                    event.operationPlanId(),
                    event.actorAccountId(),
                    event.occurredAt());
        } catch (RuntimeException first) {
            log.warn("Closing vehicle journeys failed for plan {}, retrying: {}",
                    event.operationPlanId(), first.getMessage());
            try {
                vehicleJourneyService.completeOpenJourneys(
                        event.operationPlanId(),
                        event.actorAccountId(),
                        event.occurredAt());
            } catch (RuntimeException retry) {
                log.error("Closing vehicle journeys failed for plan {}: {}",
                        event.operationPlanId(), retry.getMessage(), retry);
            }
        }
    }
}

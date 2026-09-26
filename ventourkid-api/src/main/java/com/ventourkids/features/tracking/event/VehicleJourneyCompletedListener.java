package com.ventourkids.features.tracking.event;

import com.ventourkids.features.tracking.service.VehicleJourneyService;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Closes open vehicle journeys when the operation plan is completed.
 */
@Component
public class VehicleJourneyCompletedListener {

    private final VehicleJourneyService vehicleJourneyService;

    public VehicleJourneyCompletedListener(VehicleJourneyService vehicleJourneyService) {
        this.vehicleJourneyService = vehicleJourneyService;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onOperationPlanCompleted(OperationPlanEvents.Completed event) {
        vehicleJourneyService.completeOpenJourneys(
                event.operationPlanId(),
                event.actorAccountId(),
                event.occurredAt());
    }
}

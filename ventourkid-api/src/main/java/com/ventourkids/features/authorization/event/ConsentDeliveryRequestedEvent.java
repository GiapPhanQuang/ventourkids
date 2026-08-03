package com.ventourkids.features.authorization.event;

import java.util.UUID;

public record ConsentDeliveryRequestedEvent(
        UUID linkId,
        UUID accountId,
        UUID rosterStudentId,
        UUID operationPlanId,
        String parentEmail,
        String parentPhone,
        String studentName,
        String tourName,
        String consentUrl
) {}

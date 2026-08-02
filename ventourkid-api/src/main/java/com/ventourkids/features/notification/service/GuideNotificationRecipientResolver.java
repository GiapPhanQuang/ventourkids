package com.ventourkids.features.notification.service;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Resolves account IDs of tour guides assigned to vehicles on an operation plan.
 */
@Component
public class GuideNotificationRecipientResolver {

    private final OperationVehicleRepository operationVehicleRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;

    public GuideNotificationRecipientResolver(
            OperationVehicleRepository operationVehicleRepository,
            TourGuideProfileRepository tourGuideProfileRepository) {
        this.operationVehicleRepository = operationVehicleRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
    }

    public Set<UUID> findAssignedGuideAccountIds(UUID operationPlanId) {
        if (operationPlanId == null) {
            return Set.of();
        }
        List<OperationVehicle> vehicles =
                operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(operationPlanId);
        Set<UUID> guideProfileIds = vehicles.stream()
                .map(OperationVehicle::getTourGuideProfileId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (guideProfileIds.isEmpty()) {
            return Set.of();
        }

        LinkedHashSet<UUID> accountIds = new LinkedHashSet<>();
        for (TourGuideProfile guide : tourGuideProfileRepository.findAllById(guideProfileIds)) {
            if (guide.getAccount() != null && guide.getAccount().getId() != null) {
                accountIds.add(guide.getAccount().getId());
            }
        }
        return accountIds;
    }
}

package com.ventourkids.features.notification.service;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Resolves account IDs of tour guides assigned to an operation plan —
 * via vehicle primary guide slot and roster accompanying (TOUR_GUIDE).
 */
@Component
public class GuideNotificationRecipientResolver {

    private static final Logger log = LoggerFactory.getLogger(GuideNotificationRecipientResolver.class);

    private final OperationVehicleRepository operationVehicleRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final JdbcTemplate jdbcTemplate;

    public GuideNotificationRecipientResolver(
            OperationVehicleRepository operationVehicleRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            JdbcTemplate jdbcTemplate) {
        this.operationVehicleRepository = operationVehicleRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public Set<UUID> findAssignedGuideAccountIds(UUID operationPlanId) {
        if (operationPlanId == null) {
            return Set.of();
        }

        LinkedHashSet<UUID> accountIds = new LinkedHashSet<>();
        accountIds.addAll(findFromVehicleSlots(operationPlanId));
        accountIds.addAll(findFromAccompanyingRoster(operationPlanId));

        if (accountIds.isEmpty()) {
            log.info("[OpPlanNotification] No guide accounts resolved for plan {}", operationPlanId);
        } else {
            log.info("[OpPlanNotification] Resolved {} guide account(s) for plan {}",
                    accountIds.size(), operationPlanId);
        }
        return accountIds;
    }

    /** Resolves only the guide assigned to the vehicle that owns a field alert. */
    public Set<UUID> findAssignedGuideAccountIdsForVehicle(UUID operationVehicleId) {
        if (operationVehicleId == null) {
            return Set.of();
        }

        LinkedHashSet<UUID> accountIds = new LinkedHashSet<>();
        operationVehicleRepository.findById(operationVehicleId)
                .map(OperationVehicle::getTourGuideProfileId)
                .flatMap(tourGuideProfileRepository::findById)
                .map(TourGuideProfile::getAccount)
                .filter(Objects::nonNull)
                .map(account -> account.getId())
                .filter(Objects::nonNull)
                .ifPresent(accountIds::add);

        accountIds.addAll(jdbcTemplate.query("""
                SELECT DISTINCT COALESCE(bra.account_id, guide.account_id) AS account_id
                FROM booking_roster_accompanying bra
                LEFT JOIN user_profiles guide
                  ON guide.id = bra.user_profile_id
                 AND guide.role_type = 'TOUR_GUIDE'
                 AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                WHERE bra.operation_vehicle_id = ?
                  AND bra.participant_role = 'TOUR_GUIDE'
                  AND bra.roster_status = 'ACTIVE'
                  AND COALESCE(bra.account_id, guide.account_id) IS NOT NULL
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                operationVehicleId).stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        return accountIds;
    }

    private Set<UUID> findFromVehicleSlots(UUID operationPlanId) {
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

    private Set<UUID> findFromAccompanyingRoster(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT DISTINCT COALESCE(bra.account_id, guide.account_id) AS account_id
                FROM booking_roster_accompanying bra
                LEFT JOIN user_profiles guide
                  ON guide.id = bra.user_profile_id
                 AND guide.role_type = 'TOUR_GUIDE'
                 AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                WHERE bra.operation_plan_id = ?
                  AND bra.participant_role = 'TOUR_GUIDE'
                  AND bra.roster_status = 'ACTIVE'
                  AND COALESCE(bra.account_id, guide.account_id) IS NOT NULL
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                operationPlanId).stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}

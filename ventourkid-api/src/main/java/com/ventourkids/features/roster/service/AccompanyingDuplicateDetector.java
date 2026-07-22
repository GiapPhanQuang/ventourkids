package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Detects duplicate accompanying adults within a file and within an operation plan.
 */
@Component
public class AccompanyingDuplicateDetector {
    private final StudentIdentityService identityService;
    private final BookingRosterAccompanyingRepository accompanyingRepository;

    public AccompanyingDuplicateDetector(StudentIdentityService identityService,
                                         BookingRosterAccompanyingRepository accompanyingRepository) {
        this.identityService = identityService;
        this.accompanyingRepository = accompanyingRepository;
    }

    public Optional<RosterRowError> duplicateInFile(UUID operationPlanId, AccompanyingRow row, Set<String> seenKeys) {
        String key = identityService.accompanyingIdentityHash(
                operationPlanId, row.participantRole(), row.fullName(), row.phone());
        if (!seenKeys.add(key)) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    public ExistingAccompanyingIndex loadExistingActive(UUID operationPlanId) {
        List<BookingRosterAccompanyingRepository.ExistingAccompanyingKey> activeRows =
                accompanyingRepository.findActiveKeysByOperationPlanId(operationPlanId, AccompanyingRosterStatus.ACTIVE);
        Map<String, UUID> byIdentityHash = new HashMap<>();
        for (BookingRosterAccompanyingRepository.ExistingAccompanyingKey row : activeRows) {
            byIdentityHash.put(row.getAccompanyingIdentityHash(), row.getId());
        }
        return new ExistingAccompanyingIndex(byIdentityHash);
    }

    private RosterRowError duplicateError(AccompanyingRow row) {
        return new RosterRowError(row.rowNumber(), "accompanying", RosterErrorCode.ROSTER_DUPLICATE_ACCOMPANYING,
                "Accompanying adult is duplicated in this operation plan roster");
    }

    public record ExistingAccompanyingIndex(Map<String, UUID> byIdentityHash) {
        public static ExistingAccompanyingIndex empty() {
            return new ExistingAccompanyingIndex(Map.of());
        }

        public Optional<UUID> find(String accompanyingIdentityHash) {
            return Optional.ofNullable(byIdentityHash.get(accompanyingIdentityHash));
        }
    }
}

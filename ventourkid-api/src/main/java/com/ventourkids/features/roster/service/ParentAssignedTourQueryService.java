package com.ventourkids.features.roster.service;

import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.roster.entity.ParentChildLink;
import com.ventourkids.features.roster.repository.ParentAssignedTourQueryRepository;
import com.ventourkids.features.roster.repository.ParentAssignedTourQueryRepository.AssignedTourRow;
import com.ventourkids.features.roster.repository.ParentChildLinkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ParentAssignedTourQueryService {
    private static final String VERIFIED = "VERIFIED";

    private final ParentProfileRepository parentProfileRepository;
    private final ParentChildLinkRepository parentChildLinkRepository;
    private final ParentAssignedTourQueryRepository parentAssignedTourQueryRepository;

    @Transactional(readOnly = true)
    public Optional<ParentAssignedTourSummary> listForAccount(UUID accountId) {
        if (accountId == null) {
            return Optional.empty();
        }
        Optional<ParentProfile> parentProfile = parentProfileRepository.findByAccount_Id(accountId);
        if (parentProfile.isEmpty()) {
            return Optional.empty();
        }
        UUID parentProfileId = parentProfile.get().getId();
        List<ParentChildLink> links = parentChildLinkRepository.findByParentProfileIdAndStatus(parentProfileId, VERIFIED);
        if (links.isEmpty()) {
            return Optional.of(new ParentAssignedTourSummary(0, List.of(), List.of()));
        }
        Map<UUID, String> studentNames = links.stream()
                .collect(Collectors.toMap(
                        ParentChildLink::getStudentId,
                        ParentChildLink::getStudentDisplayName,
                        (left, right) -> left,
                        LinkedHashMap::new
                ));
        List<AssignedTourFact> tours = parentAssignedTourQueryRepository
                .findAssignedTours(studentNames.keySet(), studentNames)
                .stream()
                .map(this::toFact)
                .toList();
        return Optional.of(new ParentAssignedTourSummary(links.size(), List.copyOf(studentNames.values()), tours));
    }

    private AssignedTourFact toFact(AssignedTourRow row) {
        return new AssignedTourFact(
                row.childDisplayName(),
                row.tourName(),
                row.status(),
                row.tourStartDate(),
                row.tourPackageId(),
                row.packageStatus());
    }

    public record ParentAssignedTourSummary(
            int linkedChildCount,
            List<String> linkedChildNames,
            List<AssignedTourFact> assignedTours
    ) {
    }

    public record AssignedTourFact(
            String childDisplayName,
            String tourName,
            String status,
            LocalDate tourStartDate,
            UUID tourPackageId,
            String packageStatus
    ) {
        public Optional<UUID> publicTourPackageId() {
            if (tourPackageId == null || packageStatus == null) {
                return Optional.empty();
            }
            return "PUBLISHED".equalsIgnoreCase(packageStatus)
                    ? Optional.of(tourPackageId)
                    : Optional.empty();
        }
    }
}

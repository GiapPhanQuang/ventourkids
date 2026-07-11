package com.ventourkids.features.roster.service;

import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.roster.entity.ParentChildLink;
import com.ventourkids.features.roster.entity.StudentTourAssignment;
import com.ventourkids.features.roster.repository.ParentChildLinkRepository;
import com.ventourkids.features.roster.repository.StudentTourAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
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
    private final StudentTourAssignmentRepository studentTourAssignmentRepository;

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
        List<StudentTourAssignment> assignments = studentTourAssignmentRepository.findByStudentIdIn(studentNames.keySet());
        List<AssignedTourFact> tours = new ArrayList<>();
        for (StudentTourAssignment assignment : assignments) {
            tours.add(new AssignedTourFact(
                    studentNames.get(assignment.getStudentId()),
                    assignment.getTourName(),
                    assignment.getStatus(),
                    assignment.getTourStartDate()
            ));
        }
        return Optional.of(new ParentAssignedTourSummary(links.size(), List.copyOf(studentNames.values()), tours));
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
            LocalDate tourStartDate
    ) {
    }
}

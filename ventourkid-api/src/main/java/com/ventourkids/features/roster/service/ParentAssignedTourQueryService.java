package com.ventourkids.features.roster.service;

import com.ventourkids.features.identity.entity.ParentProfile;
import com.ventourkids.features.identity.repository.ParentProfileRepository;
import com.ventourkids.features.roster.entity.ParentChildLink;
import com.ventourkids.features.roster.repository.ParentChildLinkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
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
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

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
        List<AssignedTourFact> tours = namedParameterJdbcTemplate.query("""
                        SELECT DISTINCT
                            brs.student_id,
                            tp.id AS tour_package_id,
                            tp.status AS package_status,
                            COALESCE(tp.name, 'Booking ' || left(b.id::text, 8)) AS tour_name,
                            b.status,
                            b.desired_tour_date
                        FROM booking_roster_students brs
                        JOIN operation_plans op
                            ON op.id = brs.operation_plan_id
                        JOIN bookings b
                            ON b.id = op.booking_id
                        LEFT JOIN tour_packages tp
                            ON tp.id = b.tour_package_id
                        WHERE brs.student_id IN (:studentIds)
                        ORDER BY b.desired_tour_date ASC, tour_name ASC
                        """,
                new MapSqlParameterSource("studentIds", studentNames.keySet()),
                (rs, rowNum) -> new AssignedTourFact(
                        studentNames.get(rs.getObject("student_id", UUID.class)),
                        rs.getString("tour_name"),
                        rs.getString("status"),
                        rs.getObject("desired_tour_date", LocalDate.class),
                        rs.getObject("tour_package_id", UUID.class),
                        rs.getString("package_status")
                ));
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

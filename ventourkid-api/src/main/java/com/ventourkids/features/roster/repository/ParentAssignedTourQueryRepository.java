package com.ventourkids.features.roster.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Repository
public class ParentAssignedTourQueryRepository {

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public ParentAssignedTourQueryRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    }

    public List<AssignedTourRow> findAssignedTours(Set<UUID> studentIds, Map<UUID, String> studentNames) {
        return namedParameterJdbcTemplate.query("""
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
                new MapSqlParameterSource("studentIds", studentIds),
                (rs, rowNum) -> new AssignedTourRow(
                        studentNames.get(rs.getObject("student_id", UUID.class)),
                        rs.getString("tour_name"),
                        rs.getString("status"),
                        rs.getObject("desired_tour_date", LocalDate.class),
                        rs.getObject("tour_package_id", UUID.class),
                        rs.getString("package_status")
                ));
    }

    public record AssignedTourRow(
            String childDisplayName,
            String tourName,
            String status,
            LocalDate tourStartDate,
            UUID tourPackageId,
            String packageStatus) {
    }
}

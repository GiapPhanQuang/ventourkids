package com.ventourkids.features.incident.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class IncidentDisplayContextJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public IncidentDisplayContextJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<TourDisplayRow> findTourByOperationPlanId(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT COALESCE(tp.name, 'Booking ' || left(b.id::text, 8)) AS tour_name,
                       s.name AS school_name
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN schools s ON s.id = b.school_id
                WHERE op.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> new TourDisplayRow(
                        rs.getString("tour_name"),
                        rs.getString("school_name")),
                operationPlanId);
    }

    public List<TourDisplayRow> findTourByBookingId(UUID bookingId) {
        return jdbcTemplate.query("""
                SELECT COALESCE(tp.name, 'Booking ' || left(b.id::text, 8)) AS tour_name,
                       s.name AS school_name
                FROM bookings b
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN schools s ON s.id = b.school_id
                WHERE b.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> new TourDisplayRow(
                        rs.getString("tour_name"),
                        rs.getString("school_name")),
                bookingId);
    }

    public record TourDisplayRow(String tourName, String schoolName) {
    }
}

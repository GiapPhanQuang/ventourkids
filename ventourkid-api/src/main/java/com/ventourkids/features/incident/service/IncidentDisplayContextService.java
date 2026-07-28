package com.ventourkids.features.incident.service;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Resolves human-readable tour and reporter labels for incident list/detail views.
 */
@Service
public class IncidentDisplayContextService {

    private final JdbcTemplate jdbcTemplate;
    private final AccountRepository accountRepository;

    public IncidentDisplayContextService(JdbcTemplate jdbcTemplate, AccountRepository accountRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.accountRepository = accountRepository;
    }

    public TourDisplay resolveTour(UUID bookingId, UUID operationPlanId) {
        if (operationPlanId != null) {
            List<TourDisplay> byPlan = jdbcTemplate.query("""
                    SELECT COALESCE(tp.name, 'Booking ' || left(b.id::text, 8)) AS tour_name,
                           s.name AS school_name
                    FROM operation_plans op
                    JOIN bookings b ON b.id = op.booking_id
                    LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                    LEFT JOIN schools s ON s.id = b.school_id
                    WHERE op.id = ?
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new TourDisplay(
                            rs.getString("tour_name"),
                            rs.getString("school_name")),
                    operationPlanId);
            if (!byPlan.isEmpty()) {
                return byPlan.get(0);
            }
        }

        if (bookingId != null) {
            List<TourDisplay> byBooking = jdbcTemplate.query("""
                    SELECT COALESCE(tp.name, 'Booking ' || left(b.id::text, 8)) AS tour_name,
                           s.name AS school_name
                    FROM bookings b
                    LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                    LEFT JOIN schools s ON s.id = b.school_id
                    WHERE b.id = ?
                    LIMIT 1
                    """,
                    (rs, rowNum) -> new TourDisplay(
                            rs.getString("tour_name"),
                            rs.getString("school_name")),
                    bookingId);
            if (!byBooking.isEmpty()) {
                return byBooking.get(0);
            }
        }

        return new TourDisplay("Chuyến đi", null);
    }

    public String resolveReporterName(UUID reporterId) {
        if (reporterId == null) {
            return "Không rõ";
        }
        return accountRepository.findById(reporterId)
                .map(Account::getFullName)
                .filter(name -> name != null && !name.isBlank())
                .orElse("Người báo cáo");
    }

    public record TourDisplay(String tourName, String schoolName) {
    }
}

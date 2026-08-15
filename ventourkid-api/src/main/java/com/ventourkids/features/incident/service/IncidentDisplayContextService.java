package com.ventourkids.features.incident.service;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.features.incident.dto.AffectedStudentRef;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Resolves human-readable tour and reporter labels for incident list/detail views.
 */
@Service
public class IncidentDisplayContextService {

    private final JdbcTemplate jdbcTemplate;
    private final AccountRepository accountRepository;
    private final RosterStudentNameResolver rosterStudentNameResolver;

    public IncidentDisplayContextService(
            JdbcTemplate jdbcTemplate,
            AccountRepository accountRepository,
            RosterStudentNameResolver rosterStudentNameResolver) {
        this.jdbcTemplate = jdbcTemplate;
        this.accountRepository = accountRepository;
        this.rosterStudentNameResolver = rosterStudentNameResolver;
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

    /**
     * Builds display refs for affected students. Always one entry per id.
     * Falls back to snapshot {@code studentDisplayName} then a clear placeholder.
     */
    public List<AffectedStudentRef> resolveAffectedStudents(
            List<UUID> studentIds,
            Map<String, Object> operationalContextSnapshot) {
        if (studentIds == null || studentIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> names = rosterStudentNameResolver.resolveByRosterStudentIds(studentIds);
        String snapshotName = null;
        if (operationalContextSnapshot != null) {
            Object value = operationalContextSnapshot.get("studentDisplayName");
            if (value instanceof String text && !text.isBlank()) {
                snapshotName = text.trim();
            }
        }
        List<AffectedStudentRef> refs = new ArrayList<>(studentIds.size());
        for (UUID id : studentIds) {
            String name = names.get(id);
            if (name == null || name.isBlank()) {
                name = snapshotName;
            }
            if (name == null || name.isBlank()) {
                name = "Không rõ tên";
            }
            refs.add(new AffectedStudentRef(id, name));
        }
        return refs;
    }

    public record TourDisplay(String tourName, String schoolName) {
    }
}

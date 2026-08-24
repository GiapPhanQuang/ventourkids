package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Persists operation-plan-scoped roster rows.
 */
@Service
public class BookingRosterService {
    private static final String INSERT_ROSTER_ROW_SQL = """
            insert into booking_roster_students (
                id,
                operation_plan_id,
                school_id,
                import_batch_id,
                row_number,
                full_name_encrypted,
                full_name_masked,
                date_of_birth_encrypted,
                gender,
                student_code_hash,
                roster_identity_hash,
                class_name,
                normalized_class_name,
                parent_name_encrypted,
                parent_phone_encrypted,
                parent_phone_masked,
                parent_phone_hash,
                parent_email_encrypted,
                parent_email_hash,
                identity_number_hash,
                fallback_key_hash,
                notes_encrypted,
                roster_status,
                retention_expires_at,
                created_at,
                updated_at
            ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final JdbcTemplate jdbcTemplate;
    private final AesStringConverter stringConverter = new AesStringConverter();

    public BookingRosterService(BookingRosterStudentRepository bookingRosterStudentRepository,
                                JdbcTemplate jdbcTemplate) {
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> createRows(List<BookingRosterRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<UUID> createdIds = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            createdIds.add(UUID.randomUUID());
        }
        jdbcTemplate.batchUpdate(INSERT_ROSTER_ROW_SQL, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int index) throws SQLException {
                setInsertValues(ps, rows.get(index), createdIds.get(index), Instant.now());
            }

            @Override
            public int getBatchSize() {
                return rows.size();
            }
        });
        return createdIds;
    }

    public void updateRows(List<BookingRosterUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        updates.forEach(update -> apply(update.existing(), update.row()));
        bookingRosterStudentRepository.saveAll(updates.stream().map(BookingRosterUpdate::existing).toList());
    }

    public void markActiveRowsDeleted(UUID operationPlanId, Instant deletedAt) {
        bookingRosterStudentRepository.markRowsDeletedByOperationPlanId(
                operationPlanId, RosterStatus.ACTIVE, RosterStatus.DELETED, deletedAt);
    }

    public BookingRosterStudent referenceById(UUID rosterStudentId) {
        return bookingRosterStudentRepository.getReferenceById(rosterStudentId);
    }

    private void setInsertValues(PreparedStatement ps, BookingRosterRow row, UUID id, Instant now) throws SQLException {
        RosterRow rosterRow = row.rosterRow();
        ps.setObject(1, id);
        ps.setObject(2, row.operationPlan().getId());
        ps.setObject(3, row.schoolId());
        ps.setObject(4, row.importBatch().getId());
        ps.setInt(5, rosterRow.rowNumber());
        ps.setString(6, encrypt(rosterRow.fullName()));
        ps.setString(7, maskName(rosterRow.fullName()));
        ps.setString(8, encrypt(rosterRow.dateOfBirth() == null ? null : rosterRow.dateOfBirth().toString()));
        ps.setString(9, blankToNull(rosterRow.gender()));
        ps.setString(10, blankToNull(row.studentCodeHash()));
        ps.setString(11, row.rosterIdentityHash());
        ps.setString(12, rosterRow.className().trim());
        ps.setString(13, row.normalizedClassName());
        ps.setString(14, encrypt(rosterRow.parentName()));
        ps.setString(15, encrypt(rosterRow.parentPhone()));
        ps.setString(16, maskPhone(rosterRow.parentPhone()));
        ps.setString(17, blankToNull(row.parentPhoneHash()));
        ps.setString(18, encrypt(rosterRow.parentEmail()));
        ps.setString(19, blankToNull(row.parentEmailHash()));
        ps.setString(20, blankToNull(row.identityNumberHash()));
        ps.setString(21, blankToNull(row.fallbackKeyHash()));
        ps.setString(22, encrypt(rosterRow.notes()));
        ps.setString(23, RosterStatus.ACTIVE.name());
        ps.setTimestamp(24, Timestamp.from(row.retentionExpiresAt()));
        ps.setTimestamp(25, Timestamp.from(now));
        ps.setTimestamp(26, Timestamp.from(now));
    }

    private String encrypt(String value) {
        return stringConverter.convertToDatabaseColumn(blankToNull(value));
    }

    private String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        String normalized = fullName.trim().replaceAll("\\s+", " ");
        if (normalized.length() <= 2) {
            return "*".repeat(normalized.length());
        }
        return normalized.charAt(0) + "***" + normalized.charAt(normalized.length() - 1);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() <= 4) {
            return "****";
        }
        return "*".repeat(Math.max(0, digits.length() - 4)) + digits.substring(digits.length() - 4);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void apply(BookingRosterStudent existing, BookingRosterRow row) {
        existing.updateFromImport(
                row.importBatch(),
                row.rosterRow().rowNumber(),
                row.rosterRow().fullName(),
                row.rosterRow().dateOfBirth() == null ? null : row.rosterRow().dateOfBirth().toString(),
                row.rosterRow().gender(),
                row.studentCodeHash(),
                row.rosterIdentityHash(),
                row.rosterRow().className().trim(),
                row.normalizedClassName(),
                row.rosterRow().parentName(),
                row.rosterRow().parentPhone(),
                row.parentPhoneHash(),
                row.rosterRow().parentEmail(),
                row.parentEmailHash(),
                row.identityNumberHash(),
                row.fallbackKeyHash(),
                row.rosterRow().notes(),
                row.retentionExpiresAt());
    }

    public record BookingRosterRow(
            OperationPlan operationPlan,
            UUID schoolId,
            RosterImportBatch importBatch,
            RosterRow rosterRow,
            String normalizedClassName,
            String studentCodeHash,
            String rosterIdentityHash,
            String parentPhoneHash,
            String parentEmailHash,
            String identityNumberHash,
            String fallbackKeyHash,
            Instant retentionExpiresAt) {
        public BookingRosterRow(
                OperationPlan operationPlan,
                UUID schoolId,
                RosterImportBatch importBatch,
                RosterRow rosterRow,
                String normalizedClassName,
                String studentCodeHash,
                String rosterIdentityHash,
                String parentPhoneHash,
                Instant retentionExpiresAt) {
            this(operationPlan, schoolId, importBatch, rosterRow, normalizedClassName, studentCodeHash, rosterIdentityHash,
                    parentPhoneHash, null, null, null, retentionExpiresAt);
        }
    }

    public record BookingRosterUpdate(BookingRosterStudent existing, BookingRosterRow row) {
    }
}

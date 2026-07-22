package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.AccompanyingRow;
import com.ventourkids.features.roster.entity.AccompanyingProvisionStatus;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persists operation-plan-scoped accompanying adults.
 */
@Service
public class BookingRosterAccompanyingService {
    private static final String INSERT_SQL = """
            insert into booking_roster_accompanying (
                id,
                school_id,
                import_batch_id,
                operation_plan_id,
                row_number,
                participant_role,
                full_name_encrypted,
                full_name_masked,
                phone_encrypted,
                phone_masked,
                phone_hash,
                accompanying_identity_hash,
                assigned_class_name,
                roster_status,
                account_provision_status,
                retention_expires_at,
                created_at,
                updated_at
            ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final JdbcTemplate jdbcTemplate;
    private final AesStringConverter stringConverter = new AesStringConverter();

    public BookingRosterAccompanyingService(BookingRosterAccompanyingRepository accompanyingRepository,
                                            JdbcTemplate jdbcTemplate) {
        this.accompanyingRepository = accompanyingRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public void createRows(List<AccompanyingPersistRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(INSERT_SQL, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int index) throws SQLException {
                setInsertValues(ps, rows.get(index), Instant.now());
            }

            @Override
            public int getBatchSize() {
                return rows.size();
            }
        });
    }

    public void updateRows(List<AccompanyingUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        updates.forEach(update -> apply(update.existing(), update.row()));
        accompanyingRepository.saveAll(updates.stream().map(AccompanyingUpdate::existing).toList());
    }

    public void markActiveRowsDeleted(UUID operationPlanId, Instant deletedAt) {
        accompanyingRepository.markRowsDeletedByOperationPlanId(
                operationPlanId,
                AccompanyingRosterStatus.ACTIVE,
                AccompanyingRosterStatus.DELETED,
                deletedAt);
    }

    public BookingRosterAccompanying referenceById(UUID id) {
        return accompanyingRepository.getReferenceById(id);
    }

    private void setInsertValues(PreparedStatement ps, AccompanyingPersistRow row, Instant now) throws SQLException {
        AccompanyingRow source = row.row();
        ps.setObject(1, UUID.randomUUID());
        ps.setObject(2, row.schoolId());
        ps.setObject(3, row.importBatch().getId());
        ps.setObject(4, row.operationPlan().getId());
        ps.setObject(5, source.rowNumber());
        ps.setString(6, source.participantRole().name());
        ps.setString(7, encrypt(source.fullName()));
        ps.setString(8, maskName(source.fullName()));
        ps.setString(9, encrypt(source.phone()));
        ps.setString(10, maskPhone(source.phone()));
        ps.setString(11, blankToNull(row.phoneHash()));
        ps.setString(12, row.accompanyingIdentityHash());
        ps.setString(13, blankToNull(source.assignedClassName()));
        ps.setString(14, AccompanyingRosterStatus.ACTIVE.name());
        ps.setString(15, AccompanyingProvisionStatus.PENDING.name());
        ps.setTimestamp(16, Timestamp.from(row.retentionExpiresAt()));
        ps.setTimestamp(17, Timestamp.from(now));
        ps.setTimestamp(18, Timestamp.from(now));
    }

    private void apply(BookingRosterAccompanying existing, AccompanyingPersistRow row) {
        existing.updateFromImport(
                row.importBatch(),
                row.row().rowNumber(),
                row.row().participantRole(),
                row.row().fullName(),
                row.row().phone(),
                row.phoneHash(),
                row.accompanyingIdentityHash(),
                row.row().assignedClassName(),
                row.retentionExpiresAt());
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

    public record AccompanyingPersistRow(
            OperationPlan operationPlan,
            UUID schoolId,
            RosterImportBatch importBatch,
            AccompanyingRow row,
            String phoneHash,
            String accompanyingIdentityHash,
            Instant retentionExpiresAt) {
    }

    public record AccompanyingUpdate(BookingRosterAccompanying existing, AccompanyingPersistRow row) {
    }
}

package com.ventourkids.features.roster.repository;

import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Repository
public class BookingRosterJdbcRepository {

    private static final String INSERT_SQL = """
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

    private final JdbcTemplate jdbcTemplate;

    public BookingRosterJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> batchInsertRosterRows(List<RosterInsertRow> rows) {
        List<UUID> createdIds = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            createdIds.add(UUID.randomUUID());
        }
        jdbcTemplate.batchUpdate(INSERT_SQL, new BatchPreparedStatementSetter() {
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

    private void setInsertValues(PreparedStatement ps, RosterInsertRow row, UUID id, Instant now)
            throws SQLException {
        ps.setObject(1, id);
        ps.setObject(2, row.operationPlanId());
        ps.setObject(3, row.schoolId());
        ps.setObject(4, row.importBatchId());
        ps.setInt(5, row.rowNumber());
        ps.setString(6, row.fullNameEncrypted());
        ps.setString(7, row.fullNameMasked());
        ps.setString(8, row.dateOfBirthEncrypted());
        ps.setString(9, row.gender());
        ps.setString(10, row.studentCodeHash());
        ps.setString(11, row.rosterIdentityHash());
        ps.setString(12, row.className());
        ps.setString(13, row.normalizedClassName());
        ps.setString(14, row.parentNameEncrypted());
        ps.setString(15, row.parentPhoneEncrypted());
        ps.setString(16, row.parentPhoneMasked());
        ps.setString(17, row.parentPhoneHash());
        ps.setString(18, row.parentEmailEncrypted());
        ps.setString(19, row.parentEmailHash());
        ps.setString(20, row.identityNumberHash());
        ps.setString(21, row.fallbackKeyHash());
        ps.setString(22, row.notesEncrypted());
        ps.setString(23, row.rosterStatus());
        ps.setTimestamp(24, Timestamp.from(row.retentionExpiresAt()));
        ps.setTimestamp(25, Timestamp.from(now));
        ps.setTimestamp(26, Timestamp.from(now));
    }

    public record RosterInsertRow(
            UUID operationPlanId,
            UUID schoolId,
            UUID importBatchId,
            int rowNumber,
            String fullNameEncrypted,
            String fullNameMasked,
            String dateOfBirthEncrypted,
            String gender,
            String studentCodeHash,
            String rosterIdentityHash,
            String className,
            String normalizedClassName,
            String parentNameEncrypted,
            String parentPhoneEncrypted,
            String parentPhoneMasked,
            String parentPhoneHash,
            String parentEmailEncrypted,
            String parentEmailHash,
            String identityNumberHash,
            String fallbackKeyHash,
            String notesEncrypted,
            String rosterStatus,
            Instant retentionExpiresAt) {
    }
}

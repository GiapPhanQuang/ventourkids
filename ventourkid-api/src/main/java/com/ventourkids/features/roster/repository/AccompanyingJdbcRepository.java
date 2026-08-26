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
public class AccompanyingJdbcRepository {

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
                email_encrypted,
                accompanying_identity_hash,
                assigned_class_name,
                roster_status,
                account_provision_status,
                retention_expires_at,
                created_at,
                updated_at
            ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;

    public AccompanyingJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> batchInsertAccompanyingRows(List<AccompanyingInsertRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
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

    private void setInsertValues(PreparedStatement ps, AccompanyingInsertRow row, UUID id, Instant now)
            throws SQLException {
        ps.setObject(1, id);
        ps.setObject(2, row.schoolId());
        ps.setObject(3, row.importBatchId());
        ps.setObject(4, row.operationPlanId());
        ps.setObject(5, row.rowNumber());
        ps.setString(6, row.participantRole());
        ps.setString(7, row.fullNameEncrypted());
        ps.setString(8, row.fullNameMasked());
        ps.setString(9, row.phoneEncrypted());
        ps.setString(10, row.phoneMasked());
        ps.setString(11, row.phoneHash());
        ps.setString(12, row.emailEncrypted());
        ps.setString(13, row.accompanyingIdentityHash());
        ps.setString(14, row.assignedClassName());
        ps.setString(15, row.rosterStatus());
        ps.setString(16, row.accountProvisionStatus());
        ps.setTimestamp(17, Timestamp.from(row.retentionExpiresAt()));
        ps.setTimestamp(18, Timestamp.from(now));
        ps.setTimestamp(19, Timestamp.from(now));
    }

    public record AccompanyingInsertRow(
            UUID schoolId,
            UUID importBatchId,
            UUID operationPlanId,
            int rowNumber,
            String participantRole,
            String fullNameEncrypted,
            String fullNameMasked,
            String phoneEncrypted,
            String phoneMasked,
            String phoneHash,
            String emailEncrypted,
            String accompanyingIdentityHash,
            String assignedClassName,
            String rosterStatus,
            String accountProvisionStatus,
            Instant retentionExpiresAt) {
    }
}

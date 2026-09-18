package com.ventourkids.features.roster.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

/**
 * Backfills lookup hashes so parent trip linking can match roster rows by account email.
 */
@Component
public class RosterParentEmailHashBackfillRunner implements ApplicationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(RosterParentEmailHashBackfillRunner.class);

    private final JdbcTemplate jdbcTemplate;
    private final StudentIdentityService studentIdentityService;
    private final AesStringConverter aesStringConverter = new AesStringConverter();

    public RosterParentEmailHashBackfillRunner(JdbcTemplate jdbcTemplate, StudentIdentityService studentIdentityService) {
        this.jdbcTemplate = jdbcTemplate;
        this.studentIdentityService = studentIdentityService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<EmailHashBackfillRow> rows = jdbcTemplate.query("""
                SELECT id, parent_email_encrypted
                FROM booking_roster_students
                WHERE parent_email_encrypted IS NOT NULL
                  AND roster_status = 'ACTIVE'
                  AND (parent_email_hash IS NULL OR btrim(parent_email_hash) = '')
                """,
                (rs, rowNum) -> new EmailHashBackfillRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("parent_email_encrypted")));
        int updated = 0;
        for (EmailHashBackfillRow row : rows) {
            try {
                String email = aesStringConverter.convertToEntityAttribute(row.parentEmailEncrypted());
                String hash = studentIdentityService.emailLookupHash(email);
                if (!StringUtils.hasText(hash)) {
                    continue;
                }
                updated += jdbcTemplate.update("""
                        UPDATE booking_roster_students
                        SET parent_email_hash = ?,
                            updated_at = now()
                        WHERE id = ?
                        """, hash, row.id());
            } catch (RuntimeException exception) {
                LOGGER.warn("Skipping roster parent email hash backfill for row {}", row.id(), exception);
            }
        }
        if (updated > 0) {
            LOGGER.info("Backfilled parent_email_hash for {} roster rows", updated);
        }
    }

    private record EmailHashBackfillRow(UUID id, String parentEmailEncrypted) {
    }
}

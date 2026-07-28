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
 * Backfills lookup hashes for legacy roster rows that were imported before parent phone matching.
 */
@Component
public class RosterParentPhoneHashBackfillRunner implements ApplicationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(RosterParentPhoneHashBackfillRunner.class);

    private final JdbcTemplate jdbcTemplate;
    private final StudentIdentityService studentIdentityService;
    private final AesStringConverter aesStringConverter = new AesStringConverter();

    public RosterParentPhoneHashBackfillRunner(JdbcTemplate jdbcTemplate, StudentIdentityService studentIdentityService) {
        this.jdbcTemplate = jdbcTemplate;
        this.studentIdentityService = studentIdentityService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<PhoneHashBackfillRow> rows = jdbcTemplate.query("""
                SELECT id, parent_phone_encrypted
                FROM booking_roster_students
                WHERE parent_phone_encrypted IS NOT NULL
                  AND roster_status = 'ACTIVE'
                  AND (parent_phone_hash IS NULL OR btrim(parent_phone_hash) = '')
                """,
                (rs, rowNum) -> new PhoneHashBackfillRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("parent_phone_encrypted")));
        int updated = 0;
        for (PhoneHashBackfillRow row : rows) {
            try {
                String phone = aesStringConverter.convertToEntityAttribute(row.parentPhoneEncrypted());
                String hash = studentIdentityService.phoneLookupHash(phone);
                if (!StringUtils.hasText(hash)) {
                    continue;
                }
                updated += jdbcTemplate.update("""
                        UPDATE booking_roster_students
                        SET parent_phone_hash = ?,
                            updated_at = now()
                        WHERE id = ?
                        """, hash, row.id());
            } catch (RuntimeException exception) {
                LOGGER.warn("Skipping roster parent phone hash backfill for row {}", row.id(), exception);
            }
        }
        if (updated > 0) {
            LOGGER.info("Backfilled parent_phone_hash for {} roster rows", updated);
        }
    }

    private record PhoneHashBackfillRow(UUID id, String parentPhoneEncrypted) {
    }
}

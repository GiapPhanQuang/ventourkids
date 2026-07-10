package com.ventourkids.features.aiassistant.store;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Detects whether pgvector extension and embedding columns are available.
 */
@Component
public class PgVectorAvailability {
    private static final Logger log = LoggerFactory.getLogger(PgVectorAvailability.class);

    private final JdbcTemplate jdbcTemplate;
    private final AtomicBoolean available = new AtomicBoolean(false);
    private final AtomicBoolean checked = new AtomicBoolean(false);

    public PgVectorAvailability(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isAvailable() {
        if (!checked.get()) {
            available.set(probe());
            checked.set(true);
        }
        return available.get();
    }

    public void reset() {
        checked.set(false);
    }

    private boolean probe() {
        try {
            Integer extension = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*)::int FROM pg_extension WHERE extname = 'vector'",
                    Integer.class
            );
            if (extension == null || extension == 0) {
                log.info("pgvector extension not installed — using in-memory vector store");
                return false;
            }

            Integer column = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)::int
                    FROM information_schema.columns
                    WHERE table_name = 'ai_knowledge_chunk'
                      AND column_name = 'embedding'
                    """,
                    Integer.class
            );
            if (column == null || column == 0) {
                log.info("ai_knowledge_chunk.embedding column missing — apply V28 migration for pgvector");
                return false;
            }
            return true;
        } catch (DataAccessException exception) {
            log.warn("pgvector availability check failed: {}", exception.getMessage());
            return false;
        }
    }
}

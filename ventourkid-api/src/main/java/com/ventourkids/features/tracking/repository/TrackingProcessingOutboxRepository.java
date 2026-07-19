package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingProcessingOutbox;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface TrackingProcessingOutboxRepository extends JpaRepository<TrackingProcessingOutbox, UUID> {
    List<TrackingProcessingOutbox> findByStatusAndAvailableAtLessThanEqualOrderByCreatedAt(
            String status, Instant availableAt, Pageable pageable);

    @Query(value = """
            SELECT *
              FROM tracking_processing_outbox
             WHERE status = 'PENDING'
               AND available_at <= :now
             ORDER BY created_at
             FOR UPDATE SKIP LOCKED
             LIMIT 100
            """, nativeQuery = true)
    List<TrackingProcessingOutbox> findPendingForUpdate(@Param("now") Instant now);

    @Modifying
    @Query(value = """
            DELETE FROM tracking_processing_outbox
             WHERE id IN (
                 SELECT id
                   FROM tracking_processing_outbox
                  WHERE status IN ('PROCESSED', 'FAILED')
                    AND created_at < :cutoff
                  ORDER BY created_at
                  LIMIT :batchSize
             )
            """, nativeQuery = true)
    int deleteOldTerminalRows(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}

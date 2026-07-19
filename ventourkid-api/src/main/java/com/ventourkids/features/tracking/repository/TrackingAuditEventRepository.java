package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;
import java.time.Instant;

public interface TrackingAuditEventRepository extends JpaRepository<TrackingAuditEvent, UUID> {
    List<TrackingAuditEvent> findByActorAccountIdOrderByCreatedAtDesc(UUID actorAccountId);
    List<TrackingAuditEvent> findByAssignmentIdOrderByCreatedAtDesc(UUID assignmentId);

    @Modifying
    @Query(value = """
            DELETE FROM tracking_audit_events
             WHERE id IN (
                 SELECT id FROM tracking_audit_events
                  WHERE created_at < :cutoff
                  ORDER BY created_at
                  LIMIT :batchSize
             )
            """, nativeQuery = true)
    int deleteOldEvents(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}

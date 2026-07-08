package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TrackingAuditEventRepository extends JpaRepository<TrackingAuditEvent, UUID> {
    List<TrackingAuditEvent> findByActorAccountIdOrderByCreatedAtDesc(UUID actorAccountId);
    List<TrackingAuditEvent> findByAssignmentIdOrderByCreatedAtDesc(UUID assignmentId);
}

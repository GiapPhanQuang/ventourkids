package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.RosterAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Persists PII-free roster audit events.
 */
public interface RosterAuditEventRepository extends JpaRepository<RosterAuditEvent, UUID> {
}

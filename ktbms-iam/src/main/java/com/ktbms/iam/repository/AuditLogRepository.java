package com.ktbms.iam.repository;

import com.ktbms.iam.domain.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/** AuditLog is append-only — no update/delete methods exposed (ADR-003). */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    // Intentionally limited — audit logs must never be modified or deleted
}

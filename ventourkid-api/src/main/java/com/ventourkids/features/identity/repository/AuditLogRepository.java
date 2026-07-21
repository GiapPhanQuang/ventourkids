package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>, JpaSpecificationExecutor<AuditLog> {
    List<AuditLog> findByDomainAndTargetIdOrderByCreatedAtDesc(String domain, UUID targetId);

    List<AuditLog> findByDomainAndActionAndTargetIdOrderByCreatedAtAsc(String domain, String action, UUID targetId);

    List<AuditLog> findByDomainOrderByCreatedAtDesc(String domain);
}

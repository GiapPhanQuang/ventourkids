package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.AccountAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface AccountAuditEventRepository extends JpaRepository<AccountAuditEvent, UUID>, JpaSpecificationExecutor<AccountAuditEvent> {
}

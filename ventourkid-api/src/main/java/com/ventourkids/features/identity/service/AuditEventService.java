package com.ventourkids.features.identity.service;

import com.ventourkids.features.identity.entity.AccountAuditEvent;
import com.ventourkids.features.identity.repository.AccountAuditEventRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class AuditEventService {
    private final AccountAuditEventRepository repository;

    public AuditEventService(AccountAuditEventRepository repository) {
        this.repository = repository;
    }

    public void write(UUID actorAccountId, UUID targetAccountId, String action, String reason) {
        AccountAuditEvent event = new AccountAuditEvent();
        event.setActorAccountId(actorAccountId);
        event.setTargetAccountId(targetAccountId);
        event.setAction(action);
        event.setReason(reason);
        repository.save(event);
    }
}

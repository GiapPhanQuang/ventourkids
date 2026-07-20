package com.ventourkids.features.identity.service;

import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditEventService {
    private final AuditLogRepository repository;

    public AuditEventService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void write(UUID actorAccountId, UUID targetAccountId, String action, String reason) {
        AuditLog event = AuditLog.of("ACCOUNT", action, actorAccountId, targetAccountId, "ACCOUNT");
        event.setReason(reason);
        repository.save(event);
    }

    public void writeStatusChange(String domain, UUID actorAccountId, UUID targetId, String targetType,
                                  String fromStatus, String toStatus, String reason) {
        AuditLog event = AuditLog.of(domain, "STATUS_CHANGE", actorAccountId, targetId, targetType);
        event.setFromStatus(fromStatus);
        event.setToStatus(toStatus);
        event.setReason(reason);
        repository.save(event);
    }

    public void write(String domain, String action, UUID actorAccountId, UUID targetId, String targetType,
                      String reason, Map<String, Object> payload) {
        AuditLog event = AuditLog.of(domain, action, actorAccountId, targetId, targetType);
        event.setReason(reason);
        event.setPayload(payload != null ? payload : new HashMap<>());
        repository.save(event);
    }
}

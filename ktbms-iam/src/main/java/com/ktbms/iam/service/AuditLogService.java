package com.ktbms.iam.service;

import com.ktbms.iam.domain.entity.AuditLog;
import com.ktbms.iam.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * Writes audit log entries.
 * ADR-003: audit must be written in the same @Transactional context as the action it records.
 * If audit write fails → transaction rolls back → status change is cancelled.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public void log(String eventType,
                    UUID actorUserId,
                    UUID targetUserId,
                    String reason,
                    String correlationId,
                    Map<String, Object> metadata) {
        AuditLog entry = AuditLog.builder()
            .eventType(eventType)
            .actorUserId(actorUserId)
            .targetUserId(targetUserId)
            .reason(reason)
            .correlationId(correlationId)
            .metadata(metadata)
            .build();
        auditLogRepository.save(entry);
        log.debug("Audit [{}] actor={} target={}", eventType, actorUserId, targetUserId);
    }

    // ─── Common event types ──────────────────────────────────────────────────
    public static final String EVT_ACCOUNT_REGISTERED  = "ACCOUNT_REGISTERED";
    public static final String EVT_LOGIN_SUCCESS        = "LOGIN_SUCCESS";
    public static final String EVT_LOGIN_FAILED         = "LOGIN_FAILED";
    public static final String EVT_LOGOUT               = "LOGOUT";
    public static final String EVT_TOKEN_REFRESHED      = "TOKEN_REFRESHED";
    public static final String EVT_ACCOUNT_LOCKED       = "ACCOUNT_LOCKED";
    public static final String EVT_ACCOUNT_UNLOCKED     = "ACCOUNT_UNLOCKED";
    public static final String EVT_PROFILE_VIEWED       = "PROFILE_VIEWED";
    public static final String EVT_PROFILE_UPDATED      = "PROFILE_UPDATED";
    public static final String EVT_ANON_REQUESTED       = "ANONYMIZATION_REQUESTED";
    public static final String EVT_ANON_APPROVED        = "ANONYMIZATION_APPROVED";
    public static final String EVT_ANON_COMPLETED       = "ANONYMIZATION_COMPLETED";
}

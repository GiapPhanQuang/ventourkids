package com.ventourkids.features.identity.service;

import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link AuditEventService} — mã TC: AUD (xem KTBMS-IAM-TDD-001 §S5).
 */
class AuditEventServiceTest {

    private AuditLogRepository repository;
    private AuditEventService service;

    @BeforeEach
    void setUp() {
        repository = mock(AuditLogRepository.class);
        service = new AuditEventService(repository);
    }

    private AuditLog captureSaved() {
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
        // AUD-TC-001 — write(actor,target,action,reason) ghi log ACCOUNT domain
    void writePersistsAccountAction() {
        UUID actor = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        service.write(actor, target, "PROFILE_UPDATED", "Own profile updated");

        AuditLog saved = captureSaved();
        assertEquals("ACCOUNT", saved.getDomain());
        assertEquals("PROFILE_UPDATED", saved.getAction());
        assertEquals(actor, saved.getActorAccountId());
        assertEquals(target, saved.getTargetId());
        assertEquals("ACCOUNT", saved.getTargetType());
        assertEquals("Own profile updated", saved.getReason());
    }

    @Test
        // AUD-TC-002 — writeStatusChange ghi from/to status
    void writeStatusChangePersistsTransition() {
        UUID actor = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        service.writeStatusChange("BOOKING", actor, target, "BOOKING", "DRAFT", "CONFIRMED", "finalize");

        AuditLog saved = captureSaved();
        assertEquals("BOOKING", saved.getDomain());
        assertEquals("STATUS_CHANGE", saved.getAction());
        assertEquals("DRAFT", saved.getFromStatus());
        assertEquals("CONFIRMED", saved.getToStatus());
        assertEquals("finalize", saved.getReason());
    }

    @Test
        // AUD-TC-003 — write(domain,action,...,payload) ghi payload
    void writeWithPayloadPersistsPayload() {
        UUID actor = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        service.write("TRACKING", "DEVICE_REVOKED", actor, target, "DEVICE", "revoked",
                Map.of("deviceCode", "GPS-001"));

        AuditLog saved = captureSaved();
        assertEquals("DEVICE_REVOKED", saved.getAction());
        assertEquals("GPS-001", saved.getPayload().get("deviceCode"));
    }

    @Test
        // AUD-TC-003b — payload null → dùng map rỗng, không NPE
    void writeWithNullPayloadUsesEmptyMap() {
        service.write("TRACKING", "PING", UUID.randomUUID(), UUID.randomUUID(), "DEVICE", "r", null);

        AuditLog saved = captureSaved();
        assertNotNull(saved.getPayload());
        assertEquals(0, saved.getPayload().size());
    }
}

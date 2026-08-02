package com.ventourkids.features.parent.service;

import com.ventourkids.features.parent.entity.TripFieldGrant;
import com.ventourkids.features.parent.repository.TripFieldGrantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link TripFieldGrantService} — mã TC: TFG (xem KTBMS-PARENT-TDD-001 §3.7).
 */
class TripFieldGrantServiceTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID PLAN = UUID.randomUUID();
    private static final String CAP = TripFieldGrantService.CAP_LIVESTREAM_VIEW;

    private TripFieldGrantRepository grantRepository;
    private TripFieldGrantService service;

    @BeforeEach
    void setUp() {
        grantRepository = mock(TripFieldGrantRepository.class);
        service = new TripFieldGrantService(grantRepository);
    }

    private TripFieldGrant grant(Instant expiresAt, String capsJson, String scope, UUID vehicleId) {
        TripFieldGrant g = new TripFieldGrant();
        g.setExpiresAt(expiresAt);
        g.setCapabilities(capsJson);
        g.setVehicleScope(scope);
        g.setOperationVehicleId(vehicleId);
        return g;
    }

    @Test
        // TFG-TC-001 — grant còn hiệu lực, đúng capability, scope ALL_PLAN → true
    void hasActiveReturnsTrueForValidGrant() {
        when(grantRepository.findActiveByAccountAndPlan(ACCOUNT, PLAN))
                .thenReturn(List.of(grant(Instant.now().plus(1, ChronoUnit.HOURS),
                        "[\"" + CAP + "\"]", TripFieldGrant.SCOPE_ALL_PLAN, null)));

        assertTrue(service.hasActive(ACCOUNT, PLAN, CAP, null));
    }

    @Test
        // TFG-TC-002a — tham số null → false (không truy vấn)
    void hasActiveReturnsFalseForNullArgs() {
        assertFalse(service.hasActive(null, PLAN, CAP, null));
        assertFalse(service.hasActive(ACCOUNT, null, CAP, null));
        assertFalse(service.hasActive(ACCOUNT, PLAN, "  ", null));
    }

    @Test
        // TFG-TC-002b — grant đã hết hạn → false
    void hasActiveReturnsFalseWhenExpired() {
        when(grantRepository.findActiveByAccountAndPlan(ACCOUNT, PLAN))
                .thenReturn(List.of(grant(Instant.now().minus(1, ChronoUnit.HOURS),
                        "[\"" + CAP + "\"]", TripFieldGrant.SCOPE_ALL_PLAN, null)));

        assertFalse(service.hasActive(ACCOUNT, PLAN, CAP, null));
    }

    @Test
        // TFG-TC-002c — grant không chứa capability yêu cầu → false
    void hasActiveReturnsFalseWhenCapabilityMissing() {
        when(grantRepository.findActiveByAccountAndPlan(ACCOUNT, PLAN))
                .thenReturn(List.of(grant(Instant.now().plus(1, ChronoUnit.HOURS),
                        "[\"" + TripFieldGrantService.CAP_MEDIA_UPLOAD + "\"]",
                        TripFieldGrant.SCOPE_ALL_PLAN, null)));

        assertFalse(service.hasActive(ACCOUNT, PLAN, CAP, null));
    }

    @Test
        // TFG-TC-003 — expireAllForPlan trả số row repo cập nhật
    void expireAllForPlanReturnsRepoCount() {
        when(grantRepository.expireAllForPlan(eq(PLAN), any(Instant.class))).thenReturn(3);

        assertEquals(3, service.expireAllForPlan(PLAN));
    }
}

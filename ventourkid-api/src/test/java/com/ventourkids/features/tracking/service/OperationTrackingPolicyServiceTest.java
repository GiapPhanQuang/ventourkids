package com.ventourkids.features.tracking.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link OperationTrackingPolicyService} — đọc/ghi cột jsonb tracking_policy
 * qua native query. {@code entityManager} tiêm bằng field ({@code @PersistenceContext}) nên
 * set qua {@link ReflectionTestUtils}.
 */
@ExtendWith(MockitoExtension.class)
class OperationTrackingPolicyServiceTest {

    @Mock
    private EntityManager entityManager;
    @Mock
    private Query query;

    private OperationTrackingPolicyService service;
    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new OperationTrackingPolicyService();
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
    }

    @Test
    void getTrackingPolicyJson_returnsResultText() {
        when(entityManager.createNativeQuery(contains("SELECT tracking_policy"))).thenReturn(query);
        when(query.setParameter("planId", planId)).thenReturn(query);
        when(query.getSingleResult()).thenReturn("{\"gps\":true}");

        assertThat(service.getTrackingPolicyJson(planId)).isEqualTo("{\"gps\":true}");
    }

    @Test
    void getTrackingPolicyJson_returnsEmptyObject_whenNull() {
        when(entityManager.createNativeQuery(contains("SELECT tracking_policy"))).thenReturn(query);
        when(query.setParameter("planId", planId)).thenReturn(query);
        when(query.getSingleResult()).thenReturn(null);

        assertThat(service.getTrackingPolicyJson(planId)).isEqualTo("{}");
    }

    @Test
    void updateTrackingPolicyJson_bindsParamsAndExecutes() {
        when(entityManager.createNativeQuery(contains("UPDATE operation_plans"))).thenReturn(query);
        when(query.setParameter(eq("policyJson"), eq("{\"gps\":false}"))).thenReturn(query);
        when(query.setParameter(eq("planId"), eq(planId))).thenReturn(query);

        service.updateTrackingPolicyJson(planId, "{\"gps\":false}");

        verify(query).executeUpdate();
    }
}

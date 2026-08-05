package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackingStaffService} — self-claim staff vào cột jsonb operation_plans.staff.
 */
@ExtendWith(MockitoExtension.class)
class TrackingStaffServiceTest {

    @Mock
    private EntityManager entityManager;
    @Mock
    private Query readQuery;
    @Mock
    private Query writeQuery;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private TrackingStaffService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackingStaffService(objectMapper);
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
    }

    private void stubRead(String staffJson) {
        when(entityManager.createNativeQuery(contains("SELECT"))).thenReturn(readQuery);
        when(readQuery.setParameter("planId", planId)).thenReturn(readQuery);
        when(readQuery.getSingleResult()).thenReturn(staffJson);
    }

    private void stubWrite() {
        when(entityManager.createNativeQuery(contains("UPDATE"))).thenReturn(writeQuery);
        when(writeQuery.setParameter(eq("staffJson"), anyString())).thenReturn(writeQuery);
        when(writeQuery.setParameter(eq("planId"), eq(planId))).thenReturn(writeQuery);
    }

    @Test
    void claim_newStaff_appendsEntryAndPersists() {
        stubRead("[]");
        stubWrite();

        var response = service.claim(planId, accountId, "OPS_LEAD");

        assertThat(response.getOperationPlanId()).isEqualTo(planId);
        assertThat(response.getAccountId()).isEqualTo(accountId);
        assertThat(response.getRole()).isEqualTo("OPS_LEAD");

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(writeQuery).setParameter(eq("staffJson"), jsonCaptor.capture());
        assertThat(jsonCaptor.getValue())
                .contains(accountId.toString())
                .contains("OPS_LEAD")
                .contains("\"active\":true");
    }

    @Test
    void claim_existingStaff_updatesRoleWithoutDuplicating() {
        stubRead("[{\"accountId\":\"" + accountId + "\",\"role\":\"OLD\",\"active\":false}]");
        stubWrite();

        service.claim(planId, accountId, "NEW_ROLE");

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(writeQuery).setParameter(eq("staffJson"), jsonCaptor.capture());
        String written = jsonCaptor.getValue();
        assertThat(written).contains("NEW_ROLE");
        // vẫn chỉ 1 entry cho account này (không nhân đôi)
        assertThat(written.split(accountId.toString(), -1).length - 1).isEqualTo(1);
    }

    @Test
    void listStaffJson_returnsRawColumn() {
        stubRead("[{\"accountId\":\"x\"}]");

        assertThat(service.listStaffJson(planId)).isEqualTo("[{\"accountId\":\"x\"}]");
    }
}

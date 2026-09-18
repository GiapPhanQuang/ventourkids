package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackingContractDto.OperationSummaryView;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.AccessScope;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.AccessibleOperationsPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackingOperationQueryServiceTest {

    @Mock
    private TrackingQueryJdbcRepository trackingQueryJdbcRepository;

    private TrackingOperationQueryService service;
    private final TrackingQueryJdbcRepository predicateSource =
            new TrackingQueryJdbcRepository(null, null);

    @BeforeEach
    void setUp() {
        service = new TrackingOperationQueryService(trackingQueryJdbcRepository);
    }

    @Test
    void scopesAccompanyingParentToTheirOwnActiveTripEvenWhenAccountHasStaffRole() {
        when(trackingQueryJdbcRepository.findAccessibleOperationsPage(
                any(AccessScope.class), any(UUID.class), anyString(), anyInt(), anyInt()))
                .thenReturn(new AccessibleOperationsPage(List.<OperationSummaryView>of(), 0L));

        var authentication = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_PARENT"), new SimpleGrantedAuthority("ROLE_ADMIN")));

        var result = service.listAccessibleOperations(authentication, null, 0, 20);

        assertEquals(0L, result.get("totalElements"));
        ArgumentCaptor<AccessScope> scopeCaptor = ArgumentCaptor.forClass(AccessScope.class);
        verify(trackingQueryJdbcRepository).findAccessibleOperationsPage(
                scopeCaptor.capture(), any(UUID.class), anyString(), eq(20), eq(0));
        assertEquals(AccessScope.PARENT, scopeCaptor.getValue());

        String predicate = predicateSource.accessPredicate(AccessScope.PARENT);
        assertTrue(predicate.contains("ptl.link_type = 'TRIP'"));
        assertTrue(predicate.contains("field_grant.participant_role = 'ACCOMPANYING_PARENT'"));
        assertTrue(predicate.contains("accompanying.participant_role = 'ACCOMPANYING_PARENT'"));
    }

    @Test
    void scopesSchoolRepresentativeToTheirSchoolTours() {
        when(trackingQueryJdbcRepository.findAccessibleOperationsPage(
                any(AccessScope.class), any(UUID.class), anyString(), anyInt(), anyInt()))
                .thenReturn(new AccessibleOperationsPage(List.<OperationSummaryView>of(), 0L));

        var authentication = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_SCHOOL_REPRESENTATIVE"),
                        new SimpleGrantedAuthority("TRACKING_VIEW")));

        var result = service.listAccessibleOperations(authentication, null, 0, 20);

        assertEquals(0L, result.get("totalElements"));
        ArgumentCaptor<AccessScope> scopeCaptor = ArgumentCaptor.forClass(AccessScope.class);
        verify(trackingQueryJdbcRepository).findAccessibleOperationsPage(
                scopeCaptor.capture(), any(UUID.class), anyString(), eq(20), eq(0));
        assertEquals(AccessScope.SCHOOL, scopeCaptor.getValue());

        String predicate = predicateSource.accessPredicate(AccessScope.SCHOOL);
        assertTrue(predicate.contains("role_type = 'SCHOOL_REP'"));
        assertTrue(predicate.contains("op.status IN ('APPROVED', 'READY', 'IN_PROGRESS', 'COMPLETED')"));
        assertTrue(predicate.contains("actor_srp.school_id"));
    }
}

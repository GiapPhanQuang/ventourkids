package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackingContractDto.OperationSummaryView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackingOperationQueryServiceTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    private TrackingOperationQueryService service;

    @BeforeEach
    void setUp() {
        service = new TrackingOperationQueryService(jdbc);
    }

    @Test
    void scopesAccompanyingParentToTheirOwnActiveTripEvenWhenAccountHasStaffRole() {
        when(jdbc.queryForObject(any(String.class), any(MapSqlParameterSource.class), eq(Long.class)))
                .thenReturn(0L);
        when(jdbc.query(any(String.class), any(MapSqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.<OperationSummaryView>of());

        var authentication = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_PARENT"), new SimpleGrantedAuthority("ROLE_ADMIN")));

        var result = service.listAccessibleOperations(authentication, null, 0, 20);

        assertEquals(0L, result.get("totalElements"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), any(MapSqlParameterSource.class), eq(Long.class));
        String predicate = sql.getValue();
        assertTrue(predicate.contains("ptl.link_type = 'TRIP'"));
        assertTrue(predicate.contains("field_grant.participant_role = 'ACCOMPANYING_PARENT'"));
        assertTrue(predicate.contains("accompanying.participant_role = 'ACCOMPANYING_PARENT'"));
    }

    @Test
    void scopesSchoolRepresentativeToTheirSchoolTours() {
        when(jdbc.queryForObject(any(String.class), any(MapSqlParameterSource.class), eq(Long.class)))
                .thenReturn(0L);
        when(jdbc.query(any(String.class), any(MapSqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.<OperationSummaryView>of());

        var authentication = new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_SCHOOL_REPRESENTATIVE"),
                        new SimpleGrantedAuthority("TRACKING_VIEW")));

        var result = service.listAccessibleOperations(authentication, null, 0, 20);

        assertEquals(0L, result.get("totalElements"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), any(MapSqlParameterSource.class), eq(Long.class));
        String predicate = sql.getValue();
        assertTrue(predicate.contains("role_type = 'SCHOOL_REP'"));
        assertTrue(predicate.contains("op.status IN ('APPROVED', 'READY', 'IN_PROGRESS', 'COMPLETED')"));
        assertTrue(predicate.contains("actor_srp.school_id"));
    }
}

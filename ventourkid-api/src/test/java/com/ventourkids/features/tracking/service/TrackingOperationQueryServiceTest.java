package com.ventourkids.features.tracking.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackingOperationQueryService} — phân trang + payload dashboard vận hành.
 */
@ExtendWith(MockitoExtension.class)
class TrackingOperationQueryServiceTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    private TrackingOperationQueryService service;

    @BeforeEach
    void setUp() {
        service = new TrackingOperationQueryService(jdbc);
    }

    private Authentication admin() {
        return new UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    void listAccessibleOperations_computesPaginationPayload() {
        when(jdbc.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class))).thenReturn(25L);
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenReturn(List.of());

        Map<String, Object> payload = service.listAccessibleOperations(admin(), "", 0, 10);

        assertThat(payload.get("totalElements")).isEqualTo(25L);
        assertThat(payload.get("totalPages")).isEqualTo(3); // ceil(25/10)
        assertThat(payload.get("number")).isEqualTo(0);
        assertThat(payload.get("size")).isEqualTo(10);
        assertThat(payload.get("content")).isEqualTo(List.of());
    }

    @Test
    void listAccessibleOperations_clampsPageSizeTo100() {
        when(jdbc.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenReturn(List.of());

        Map<String, Object> payload = service.listAccessibleOperations(admin(), null, -5, 500);

        assertThat(payload.get("size")).isEqualTo(100); // clamp trần
        assertThat(payload.get("number")).isEqualTo(0); // page âm → 0
    }
}

package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.service.TrackingRealtimeTicketService.TicketClaims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackingRealtimeTicketService} — cấp/tiêu vé realtime one-time trên Redis.
 */
@ExtendWith(MockitoExtension.class)
class TrackingRealtimeTicketServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    private TrackingRealtimeTicketService service;

    private final UUID accountId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackingRealtimeTicketService(redisTemplate, objectMapper);
    }

    private Authentication authenticated() {
        return new UsernamePasswordAuthenticationToken(
                accountId.toString(), null, List.of(new SimpleGrantedAuthority("TOUR_GUIDE")));
    }

    @Test
    void create_nullAuth_deniesScope() {
        AppException ex = assertThrows(AppException.class, () -> service.create(null, planId));
        assertThat(ex.getCode()).isEqualTo("LOCATION_SCOPE_DENIED");
    }

    @Test
    void create_nullPlan_failsValidation() {
        AppException ex = assertThrows(AppException.class, () -> service.create(authenticated(), null));
        assertThat(ex.getCode()).isEqualTo("TELEMETRY_VALIDATION_FAILED");
    }

    @Test
    void create_valid_storesTicketAndReturnsResponse() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        var response = service.create(authenticated(), planId);

        assertThat(response.getTicket()).isNotBlank();
        assertThat(response.getStreamUrl()).contains(response.getTicket());
        assertThat(response.getExpiresAt()).isAfter(Instant.now());
        verify(valueOps).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void consume_nullOrBlank_invalidTicket() {
        assertThat(assertThrows(AppException.class, () -> service.consume(null)).getCode())
                .isEqualTo("REALTIME_TICKET_INVALID");
        assertThat(assertThrows(AppException.class, () -> service.consume("  ")).getCode())
                .isEqualTo("REALTIME_TICKET_INVALID");
    }

    @Test
    void consume_notFound_invalidTicket() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.getAndDelete(anyString())).thenReturn(null);

        assertThat(assertThrows(AppException.class, () -> service.consume("ghost")).getCode())
                .isEqualTo("REALTIME_TICKET_INVALID");
    }

    @Test
    void consume_validClaims_returnsClaims() throws Exception {
        TicketClaims stored = new TicketClaims(accountId, "TOUR_GUIDE", planId, Instant.now().plusSeconds(30));
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.getAndDelete(anyString())).thenReturn(objectMapper.writeValueAsString(stored));

        TicketClaims claims = service.consume("a-ticket");

        assertThat(claims.accountId()).isEqualTo(accountId);
        assertThat(claims.operationPlanId()).isEqualTo(planId);
        assertThat(claims.role()).isEqualTo("TOUR_GUIDE");
    }

    @Test
    void consume_expiredClaims_invalidTicket() throws Exception {
        TicketClaims stored = new TicketClaims(accountId, "TOUR_GUIDE", planId, Instant.now().minusSeconds(5));
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.getAndDelete(anyString())).thenReturn(objectMapper.writeValueAsString(stored));

        assertThat(assertThrows(AppException.class, () -> service.consume("expired")).getCode())
                .isEqualTo("REALTIME_TICKET_INVALID");
    }
}

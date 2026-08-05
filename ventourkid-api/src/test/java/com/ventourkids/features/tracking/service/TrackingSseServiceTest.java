package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.service.TrackingRealtimeTicketService.TicketClaims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackingSseService} — mở SSE stream theo vé + fan-out event theo op plan.
 */
@ExtendWith(MockitoExtension.class)
class TrackingSseServiceTest {

    @Mock
    private TrackingRealtimeTicketService ticketService;

    private TrackingSseService service;

    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackingSseService(ticketService);
    }

    private TicketClaims claims() {
        return new TicketClaims(UUID.randomUUID(), "TOUR_GUIDE", planId, Instant.now().plusSeconds(60));
    }

    @Test
    void open_invalidTicket_propagates() {
        when(ticketService.consume("bad"))
                .thenThrow(new AppException("REALTIME_TICKET_INVALID", "invalid", HttpStatus.UNAUTHORIZED));

        assertThrows(AppException.class, () -> service.open("bad"));
    }

    @Test
    void open_validTicket_consumesAndReturnsEmitter() {
        when(ticketService.consume("good")).thenReturn(claims());

        SseEmitter emitter = service.open("good");

        assertThat(emitter).isNotNull();
        verify(ticketService).consume("good");
    }

    @Test
    void publishEvent_nullPlan_noop() {
        service.publishEvent(null, "loc.update", "{}");
        verifyNoInteractions(ticketService);
    }

    @Test
    void publishEvent_noClientsForPlan_noop() {
        // không có client nào đăng ký → không ném lỗi
        service.publishEvent(UUID.randomUUID(), "loc.update", "{}");
    }

    @Test
    void openThenPublish_deliversWithoutError() {
        when(ticketService.consume("good")).thenReturn(claims());
        service.open("good");

        // có client cho planId → fan-out; emitter mới chưa gắn response, send không được ném ra ngoài
        service.publishEvent(planId, "loc.update", "{\"lat\":10}");
    }
}

package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.RealtimeTicketRequest;
import com.ventourkids.features.tracking.dto.RealtimeTicketResponse;
import com.ventourkids.features.tracking.service.TrackingRealtimeTicketService;
import com.ventourkids.features.tracking.service.TrackingSseService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/tracking")
public class TrackingRealtimeController {
    private final TrackingRealtimeTicketService ticketService;
    private final TrackingSseService sseService;

    public TrackingRealtimeController(
            TrackingRealtimeTicketService ticketService,
            TrackingSseService sseService) {
        this.ticketService = ticketService;
        this.sseService = sseService;
    }

    @PostMapping("/realtime-tickets")
    public ApiResponse<RealtimeTicketResponse> createTicket(
            @Valid @RequestBody RealtimeTicketRequest request,
            Authentication authentication) {
        return ApiResponse.success("Realtime ticket created",
                ticketService.create(authentication, request.operationPlanId()));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @RequestParam String ticket,
            @RequestParam(value = "lastEventId", required = false) String lastEventIdQuery,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventIdHeader,
            @RequestHeader(value = "X-Request-ID", required = false) String requestId,
            HttpServletRequest request) {
        String lastEventId = lastEventIdQuery == null || lastEventIdQuery.isBlank()
                ? lastEventIdHeader
                : lastEventIdQuery;
        return sseService.open(ticket, lastEventId, requestId,
                clientIp(request), request.getHeader("User-Agent"));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",", 2)[0].trim();
        }
        return request.getRemoteAddr();
    }
}

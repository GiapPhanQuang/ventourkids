package com.ventourkids.features.tracking.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.tracking.dto.TrackingContractDto.RealtimeTicketRequest;
import com.ventourkids.features.tracking.dto.TrackingContractDto.RealtimeTicketResponse;
import com.ventourkids.features.tracking.service.TrackingRealtimeTicketService;
import com.ventourkids.features.tracking.service.TrackingSseService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/tracking")
@RequiredArgsConstructor
public class TrackingRealtimeController {

    private final TrackingRealtimeTicketService ticketService;
    private final TrackingSseService trackingSseService;

    @PostMapping("/realtime-tickets")
    public ApiResponse<RealtimeTicketResponse> createTicket(
            @RequestBody RealtimeTicketRequest request,
            Authentication authentication) {
        return ApiResponse.success("Realtime ticket created",
                ticketService.create(authentication, request.getOperationPlanId()));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam String ticket) {
        return trackingSseService.open(ticket);
    }
}

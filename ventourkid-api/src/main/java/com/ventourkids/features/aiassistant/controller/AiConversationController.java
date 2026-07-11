package com.ventourkids.features.aiassistant.controller;

import com.ventourkids.features.aiassistant.dto.AiConversationDetailResponse;
import com.ventourkids.features.aiassistant.dto.AiConversationResponse;
import com.ventourkids.features.aiassistant.dto.AiStreamMessageRequest;
import com.ventourkids.features.aiassistant.dto.CreateAiConversationRequest;
import com.ventourkids.features.aiassistant.service.AiClientContextResolver;
import com.ventourkids.features.aiassistant.service.AiConversationService;
import com.ventourkids.features.aiassistant.service.AiQueryRateLimitService;
import com.ventourkids.features.aiassistant.service.AiStreamService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "AI Assistant", description = "Conversation and streaming endpoints")
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiConversationController {
    private final AiConversationService conversationService;
    private final AiStreamService streamService;
    private final AiQueryRateLimitService rateLimitService;
    private final AiClientContextResolver clientContextResolver;

    @Operation(summary = "Create or resume an AI conversation for the browser session")
    @PostMapping("/conversations")
    public AiConversationResponse createConversation(
            @Valid @RequestBody(required = false) CreateAiConversationRequest request,
            HttpServletRequest httpRequest) {
        String sessionId = request != null ? request.sessionId() : null;
        var context = clientContextResolver.enrichFromSessionHint(
                clientContextResolver.resolve(httpRequest),
                sessionId
        );
        return conversationService.getOrCreate(sessionId, context);
    }

    @Operation(summary = "Load conversation messages by browser session id")
    @GetMapping("/conversations/{sessionId}")
    public AiConversationDetailResponse getConversation(
            @PathVariable String sessionId,
            HttpServletRequest httpRequest) {
        var context = clientContextResolver.enrichFromSessionHint(
                clientContextResolver.resolve(httpRequest),
                sessionId
        );
        return conversationService.getBySessionId(sessionId, context);
    }

    @Operation(summary = "Stream an AI assistant reply using SSE")
    @PostMapping(value = "/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamMessage(
            @Valid @RequestBody AiStreamMessageRequest request,
            HttpServletRequest httpRequest) {
        var context = clientContextResolver.resolve(httpRequest);
        rateLimitService.check(context);
        SseEmitter emitter = streamService.streamMessage(request.conversationId(), request.question(), context);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .header("X-Accel-Buffering", "no")
                .body(emitter);
    }
}

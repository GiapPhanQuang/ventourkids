package com.ventourkids.features.aiassistant.controller;

import com.ventourkids.features.aiassistant.dto.AiQueryRequest;
import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.service.AiQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller for the VentourKids AI Assistant RAG query endpoint.
 */
@Tag(name = "AI Assistant", description = "Grounded Q&A from the approved VentourKids knowledge base")
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiQueryController {
    private final AiQueryService aiQueryService;

    @Operation(summary = "Ask the AI assistant using approved knowledge base context")
    @PostMapping("/query")
    public AiQueryResponse query(@Valid @RequestBody AiQueryRequest request) {
        return aiQueryService.answerQuestion(request.question());
    }
}

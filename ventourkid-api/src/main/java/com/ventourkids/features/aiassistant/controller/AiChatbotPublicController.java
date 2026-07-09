package com.ventourkids.features.aiassistant.controller;

import com.ventourkids.features.aiassistant.dto.AiChatbotPublicConfigResponse;
import com.ventourkids.features.aiassistant.service.AiChatbotConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AI Assistant", description = "Public chatbot configuration")
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiChatbotPublicController {
    private final AiChatbotConfigService chatbotConfigService;

    @Operation(summary = "Get public chatbot configuration")
    @GetMapping("/config")
    public AiChatbotPublicConfigResponse getPublicConfig() {
        return chatbotConfigService.getPublicConfig();
    }
}

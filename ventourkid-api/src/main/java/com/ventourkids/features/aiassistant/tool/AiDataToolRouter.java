package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.service.AiPolicyService;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class AiDataToolRouter {
    private final AiPolicyService aiPolicyService;
    private final AiDataToolRegistry registry;

    public AiDataToolRouter(AiPolicyService aiPolicyService, AiDataToolRegistry registry) {
        this.aiPolicyService = aiPolicyService;
        this.registry = registry;
    }

    public Optional<AiDataToolResult> route(String question, AiQueryClientContext context) {
        if (!aiPolicyService.dataToolsEnabled()) {
            return Optional.empty();
        }
        return registry.tools().stream()
                .filter(tool -> tool.isAllowed(context))
                .filter(tool -> tool.matches(question))
                .findFirst()
                .map(tool -> tool.execute(question, context));
    }
}

package com.ventourkids.features.aiassistant.tool;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AiDataToolRegistry {
    private final List<AiDataTool> tools;

    public AiDataToolRegistry(List<AiDataTool> tools) {
        this.tools = List.copyOf(tools);
    }

    public List<AiDataTool> tools() {
        return tools;
    }
}

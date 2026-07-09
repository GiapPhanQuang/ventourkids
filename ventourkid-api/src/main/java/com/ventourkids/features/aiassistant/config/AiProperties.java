package com.ventourkids.features.aiassistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the AI Assistant RAG module.
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(
        KnowledgeBase knowledgeBase,
        Retrieval retrieval,
        Cache cache
) {
    public record KnowledgeBase(
            String classpathLocation,
            boolean excludePlaceholders,
            String uploadDirectory
    ) {
    }

    public record Retrieval(
            int topK,
            double similarityThreshold,
            int maxQuestionLength
    ) {
    }

    public record Cache(
            boolean enabled,
            String filePath
    ) {
    }
}

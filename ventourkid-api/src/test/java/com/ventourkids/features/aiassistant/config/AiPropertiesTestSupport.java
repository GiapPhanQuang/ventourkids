package com.ventourkids.features.aiassistant.config;

/**
 * Default {@link AiProperties} values for unit tests.
 */
public final class AiPropertiesTestSupport {
    private AiPropertiesTestSupport() {
    }

    public static AiProperties defaults() {
        return new AiProperties(
                new AiProperties.KnowledgeBase("classpath:ai/test-knowledge-base.md", true, "./data/ai-knowledge"),
                new AiProperties.Retrieval(5, 0.38, 0.18, 0.12, 0.70, 500),
                new AiProperties.Cache(false, "./data/ai-knowledge-vectors.json"),
                new AiProperties.RateLimit(30, 60),
                new AiProperties.VectorStore("memory", 500, true)
        );
    }

    public static AiProperties withCacheFile(String filePath) {
        return new AiProperties(
                new AiProperties.KnowledgeBase("classpath:ai/test-knowledge-base.md", true, "./data/ai-knowledge"),
                new AiProperties.Retrieval(5, 0.38, 0.18, 0.12, 0.70, 500),
                new AiProperties.Cache(true, filePath),
                new AiProperties.RateLimit(30, 60),
                new AiProperties.VectorStore("memory", 500, true)
        );
    }
}

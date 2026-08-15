package com.ventourkids.integration.openai;

import com.ventourkids.common.exception.AppException;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import dev.langchain4j.model.output.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * OpenAI embeddings client backed by LangChain4j.
 */
@Component
public class OpenAiEmbeddingClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiEmbeddingClient.class);
    /** OpenAI accepts large batches; keep requests bounded for latency/timeouts. */
    private static final int EMBED_BATCH_SIZE = 64;

    private final OpenAiProperties properties;
    private volatile EmbeddingModel embeddingModel;

    public OpenAiEmbeddingClient(OpenAiProperties properties) {
        this.properties = properties;
    }

    public float[] embed(String text) {
        List<float[]> vectors = embedAll(List.of(text));
        return vectors.get(0);
    }

    /**
     * Embed many texts in as few OpenAI round-trips as possible (batched {@code embedAll}).
     */
    public List<float[]> embedAll(List<String> texts) {
        if (!properties.isConfigured()) {
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI API key is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        for (String text : texts) {
            if (!StringUtils.hasText(text)) {
                throw new AppException("VALIDATION_FAILED", "Embedding input is required", HttpStatus.BAD_REQUEST);
            }
        }

        try {
            List<float[]> vectors = new ArrayList<>(texts.size());
            for (int start = 0; start < texts.size(); start += EMBED_BATCH_SIZE) {
                int end = Math.min(start + EMBED_BATCH_SIZE, texts.size());
                List<TextSegment> segments = texts.subList(start, end).stream()
                        .map(TextSegment::from)
                        .toList();
                Response<List<Embedding>> response = embeddingModel().embedAll(segments);
                if (response == null || response.content() == null || response.content().size() != segments.size()) {
                    throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI returned an empty embedding response",
                            HttpStatus.SERVICE_UNAVAILABLE);
                }
                for (Embedding embedding : response.content()) {
                    if (embedding == null) {
                        throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI returned an empty embedding response",
                                HttpStatus.SERVICE_UNAVAILABLE);
                    }
                    vectors.add(embedding.vector());
                }
            }
            return vectors;
        } catch (AppException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("OpenAI embedding request failed: {}", exception.getMessage());
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI embedding request failed",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private EmbeddingModel embeddingModel() {
        EmbeddingModel current = embeddingModel;
        if (current == null) {
            synchronized (this) {
                current = embeddingModel;
                if (current == null) {
                    current = OpenAiEmbeddingModel.builder()
                            .apiKey(properties.apiKey())
                            .baseUrl(normalizeBaseUrl(properties.baseUrl()))
                            .modelName(properties.embeddingModel())
                            .timeout(Duration.ofSeconds(Math.max(properties.timeoutSeconds(), 1)))
                            .maxRetries(1)
                            .maxSegmentsPerBatch(EMBED_BATCH_SIZE)
                            .build();
                    embeddingModel = current;
                }
            }
        }
        return current;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String effectiveBaseUrl = StringUtils.hasText(baseUrl) ? baseUrl : "https://api.openai.com";
        String normalized = effectiveBaseUrl.replaceAll("/+$", "");
        return normalized.endsWith("/v1") ? normalized : normalized + "/v1";
    }
}

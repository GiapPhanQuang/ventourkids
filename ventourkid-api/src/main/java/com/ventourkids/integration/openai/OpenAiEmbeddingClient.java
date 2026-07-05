package com.ventourkids.integration.openai;

import com.ventourkids.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;

/**
 * OpenAI embeddings client using the REST API.
 */
@Component
public class OpenAiEmbeddingClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiEmbeddingClient.class);

    private final OpenAiProperties properties;
    private final RestClient restClient;

    public OpenAiEmbeddingClient(OpenAiProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(properties.timeoutSeconds()))
                .build();
    }

    public float[] embed(String text) {
        if (!properties.isConfigured()) {
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI API key is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (!StringUtils.hasText(text)) {
            throw new AppException("VALIDATION_FAILED", "Embedding input is required", HttpStatus.BAD_REQUEST);
        }

        String url = properties.baseUrl().replaceAll("/+$", "") + "/v1/embeddings";
        OpenAiEmbeddingModels.EmbeddingRequest request = new OpenAiEmbeddingModels.EmbeddingRequest(
                properties.embeddingModel(),
                text
        );

        try {
            OpenAiEmbeddingModels.EmbeddingResponse response = restClient.post()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(OpenAiEmbeddingModels.EmbeddingResponse.class);

            if (response == null || response.data() == null || response.data().isEmpty()) {
                throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI returned an empty embedding response",
                        HttpStatus.SERVICE_UNAVAILABLE);
            }

            List<Double> values = response.data().get(0).embedding();
            float[] embedding = new float[values.size()];
            for (int index = 0; index < values.size(); index++) {
                embedding[index] = values.get(index).floatValue();
            }
            return embedding;
        } catch (RestClientException exception) {
            log.warn("OpenAI embedding request failed: {}", exception.getMessage());
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI embedding request failed",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private static SimpleClientHttpRequestFactory requestFactory(int timeoutSeconds) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMillis = (int) Duration.ofSeconds(Math.max(timeoutSeconds, 1)).toMillis();
        factory.setConnectTimeout(timeoutMillis);
        factory.setReadTimeout(timeoutMillis);
        return factory;
    }
}

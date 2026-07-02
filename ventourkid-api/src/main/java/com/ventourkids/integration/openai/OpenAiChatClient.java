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
 * OpenAI chat completions client for grounded RAG answers.
 */
@Component
public class OpenAiChatClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiChatClient.class);

    private final OpenAiProperties properties;
    private final RestClient restClient;

    public OpenAiChatClient(OpenAiProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .requestFactory(requestFactory(properties.timeoutSeconds()))
                .build();
    }

    public String generate(String systemPrompt, String userPrompt) {
        if (!properties.isConfigured()) {
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI API key is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }

        String url = properties.baseUrl().replaceAll("/+$", "") + "/v1/chat/completions";
        OpenAiChatModels.ChatCompletionRequest request = new OpenAiChatModels.ChatCompletionRequest(
                properties.chatModel(),
                List.of(
                        new OpenAiChatModels.ChatMessage("system", systemPrompt),
                        new OpenAiChatModels.ChatMessage("user", userPrompt)
                ),
                0.0d
        );

        try {
            OpenAiChatModels.ChatCompletionResponse response = restClient.post()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(OpenAiChatModels.ChatCompletionResponse.class);

            if (response == null || response.choices() == null || response.choices().isEmpty()) {
                throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI returned an empty chat response",
                        HttpStatus.SERVICE_UNAVAILABLE);
            }

            String content = response.choices().get(0).message().content();
            if (!StringUtils.hasText(content)) {
                throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI returned blank content",
                        HttpStatus.SERVICE_UNAVAILABLE);
            }
            return content.trim();
        } catch (RestClientException exception) {
            log.warn("OpenAI chat request failed: {}", exception.getMessage());
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI chat request failed",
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

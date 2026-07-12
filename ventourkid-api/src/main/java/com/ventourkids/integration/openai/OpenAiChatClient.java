package com.ventourkids.integration.openai;

import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * OpenAI chat completions client for grounded RAG answers.
 */
@Component
public class OpenAiChatClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiChatClient.class);

    private final OpenAiProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public OpenAiChatClient(
            OpenAiProperties properties,
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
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

    public void streamGenerate(
            String systemPrompt,
            List<OpenAiChatModels.ChatMessage> history,
            String userPrompt,
            Consumer<String> onToken) {
        if (!properties.isConfigured()) {
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI API key is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }

        List<OpenAiChatModels.ChatMessage> messages = new ArrayList<>();
        messages.add(new OpenAiChatModels.ChatMessage("system", systemPrompt));
        if (history != null) {
            messages.addAll(history);
        }
        messages.add(new OpenAiChatModels.ChatMessage("user", userPrompt));

        String url = properties.baseUrl().replaceAll("/+$", "") + "/v1/chat/completions";
        OpenAiChatModels.ChatCompletionRequest request = new OpenAiChatModels.ChatCompletionRequest(
                properties.chatModel(),
                messages,
                0.0d,
                true
        );

        try {
            restClient.post()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .exchange((httpRequest, response) -> {
                        try (InputStream body = response.getBody();
                             BufferedReader reader = new BufferedReader(
                                     new InputStreamReader(body, StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                if (!line.startsWith("data:")) {
                                    continue;
                                }
                                String payload = line.substring("data:".length()).trim();
                                if ("[DONE]".equals(payload)) {
                                    break;
                                }
                                OpenAiChatModels.ChatCompletionChunk chunk = objectMapper.readValue(
                                        payload,
                                        OpenAiChatModels.ChatCompletionChunk.class
                                );
                                if (chunk.choices() == null || chunk.choices().isEmpty()) {
                                    continue;
                                }
                                OpenAiChatModels.ChatMessageDelta delta = chunk.choices().get(0).delta();
                                if (delta != null && StringUtils.hasText(delta.content())) {
                                    onToken.accept(delta.content());
                                }
                            }
                        }
                        return null;
                    });
        } catch (RestClientException exception) {
            log.warn("OpenAI stream request failed: {}", exception.getMessage());
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI stream request failed",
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

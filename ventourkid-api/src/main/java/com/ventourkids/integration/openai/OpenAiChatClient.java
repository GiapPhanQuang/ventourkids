package com.ventourkids.integration.openai;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import com.ventourkids.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * OpenAI chat completions client for grounded RAG answers.
 */
@Component
public class OpenAiChatClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiChatClient.class);

    private final OpenAiProperties properties;
    private volatile ChatModel chatModel;
    private volatile StreamingChatModel streamingChatModel;

    public OpenAiChatClient(OpenAiProperties properties) {
        this.properties = properties;
    }

    public String generate(String systemPrompt, String userPrompt) {
        requireConfigured();

        try {
            ChatResponse response = chatModel().chat(List.of(
                    SystemMessage.from(systemPrompt),
                    UserMessage.from(userPrompt)
            ));
            String content = response != null && response.aiMessage() != null
                    ? response.aiMessage().text()
                    : null;
            if (!StringUtils.hasText(content)) {
                throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI returned blank content",
                        HttpStatus.SERVICE_UNAVAILABLE);
            }
            return content.trim();
        } catch (AppException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("OpenAI chat request failed: {}", exception.getMessage());
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI chat request failed",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /**
     * Multimodal chat for Vision OCR (e.g. contract page images as PNG base64).
     * @param imagePngBase64 list of base64-encoded PNG pages (no data: prefix)
     */
    public String generateWithImages(String systemPrompt, String userPrompt, List<String> imagePngBase64) {
        requireConfigured();
        try {
            List<dev.langchain4j.data.message.Content> parts = new ArrayList<>();
            parts.add(dev.langchain4j.data.message.TextContent.from(userPrompt));
            if (imagePngBase64 != null) {
                for (String b64 : imagePngBase64) {
                    if (StringUtils.hasText(b64)) {
                        parts.add(dev.langchain4j.data.message.ImageContent.from(b64, "image/png"));
                    }
                }
            }
            ChatResponse response = chatModel().chat(List.of(
                    SystemMessage.from(systemPrompt),
                    UserMessage.from(parts.toArray(dev.langchain4j.data.message.Content[]::new))
            ));
            String content = response != null && response.aiMessage() != null
                    ? response.aiMessage().text()
                    : null;
            if (!StringUtils.hasText(content)) {
                throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI returned blank content",
                        HttpStatus.SERVICE_UNAVAILABLE);
            }
            return content.trim();
        } catch (AppException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("OpenAI vision request failed: {}", exception.getMessage());
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI vision request failed",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    public void streamGenerate(
            String systemPrompt,
            List<OpenAiChatModels.ChatMessage> history,
            String userPrompt,
            Consumer<String> onToken) {
        requireConfigured();

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(SystemMessage.from(systemPrompt));
        if (history != null) {
            messages.addAll(toLangChainMessages(history));
        }
        messages.add(UserMessage.from(userPrompt));

        CountDownLatch complete = new CountDownLatch(1);
        AtomicReference<Throwable> streamError = new AtomicReference<>();

        try {
            streamingChatModel().chat(messages, new StreamingChatResponseHandler() {
                @Override
                public void onPartialResponse(String partialResponse) {
                    if (StringUtils.hasText(partialResponse)) {
                        onToken.accept(partialResponse);
                    }
                }

                @Override
                public void onCompleteResponse(ChatResponse completeResponse) {
                    complete.countDown();
                }

                @Override
                public void onError(Throwable error) {
                    streamError.set(error);
                    complete.countDown();
                }
            });
            complete.await();
            if (streamError.get() != null) {
                throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI stream request failed",
                        HttpStatus.SERVICE_UNAVAILABLE);
            }
        } catch (AppException exception) {
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI stream request interrupted",
                    HttpStatus.SERVICE_UNAVAILABLE);
        } catch (RuntimeException exception) {
            log.warn("OpenAI stream request failed: {}", exception.getMessage());
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI stream request failed",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private ChatModel chatModel() {
        ChatModel current = chatModel;
        if (current == null) {
            synchronized (this) {
                current = chatModel;
                if (current == null) {
                    current = buildChatModel(properties);
                    chatModel = current;
                }
            }
        }
        return current;
    }

    private StreamingChatModel streamingChatModel() {
        StreamingChatModel current = streamingChatModel;
        if (current == null) {
            synchronized (this) {
                current = streamingChatModel;
                if (current == null) {
                    current = buildStreamingChatModel(properties);
                    streamingChatModel = current;
                }
            }
        }
        return current;
    }

    private void requireConfigured() {
        if (!properties.isConfigured()) {
            throw new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI API key is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private static ChatModel buildChatModel(OpenAiProperties properties) {
        return OpenAiChatModel.builder()
                .apiKey(properties.apiKey())
                .baseUrl(normalizeBaseUrl(properties.baseUrl()))
                .modelName(properties.chatModel())
                .temperature(0.0d)
                .timeout(timeout(properties.timeoutSeconds()))
                .maxRetries(1)
                .build();
    }

    private static StreamingChatModel buildStreamingChatModel(OpenAiProperties properties) {
        return OpenAiStreamingChatModel.builder()
                .apiKey(properties.apiKey())
                .baseUrl(normalizeBaseUrl(properties.baseUrl()))
                .modelName(properties.chatModel())
                .temperature(0.0d)
                .timeout(timeout(properties.timeoutSeconds()))
                .build();
    }

    private static List<ChatMessage> toLangChainMessages(List<OpenAiChatModels.ChatMessage> history) {
        return history.stream()
                .filter(message -> message != null && StringUtils.hasText(message.content()))
                .map(OpenAiChatClient::toLangChainMessage)
                .toList();
    }

    private static ChatMessage toLangChainMessage(OpenAiChatModels.ChatMessage message) {
        if ("assistant".equalsIgnoreCase(message.role())) {
            return AiMessage.from(message.content());
        }
        if ("system".equalsIgnoreCase(message.role())) {
            return SystemMessage.from(message.content());
        }
        return UserMessage.from(message.content());
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String effectiveBaseUrl = StringUtils.hasText(baseUrl) ? baseUrl : "https://api.openai.com";
        String normalized = effectiveBaseUrl.replaceAll("/+$", "");
        return normalized.endsWith("/v1") ? normalized : normalized + "/v1";
    }

    private static Duration timeout(int timeoutSeconds) {
        return Duration.ofSeconds(Math.max(timeoutSeconds, 1));
    }
}

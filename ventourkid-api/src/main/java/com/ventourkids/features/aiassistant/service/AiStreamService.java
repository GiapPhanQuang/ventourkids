package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.dto.AiSuggestedTour;
import com.ventourkids.features.aiassistant.entity.AiConversation;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.model.AiQueryPipelineResult;
import com.ventourkids.integration.openai.OpenAiChatClient;
import com.ventourkids.integration.openai.OpenAiChatModels;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
public class AiStreamService {
    private static final long SSE_TIMEOUT_MS = 120_000L;

    private final AiQueryService aiQueryService;
    private final AiConversationService conversationService;
    private final AiChatbotConfigService chatbotConfigService;
    private final AiChatQueryLogService queryLogService;
    private final OpenAiChatClient openAiChatClient;
    private final AiClientContextResolver clientContextResolver;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public SseEmitter streamMessage(UUID conversationId, String question, AiQueryClientContext context) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        AiConversation conversation = conversationService.findConversationOrThrow(conversationId);
        AiQueryClientContext effectiveContext = clientContextResolver.enrichFromConversation(context, conversation);
        conversationService.validateSessionAccess(conversation.getSessionId(), effectiveContext);

        executor.execute(() -> processStream(conversationId, question, effectiveContext, emitter));
        return emitter;
    }

    private void processStream(
            UUID conversationId,
            String question,
            AiQueryClientContext context,
            SseEmitter emitter) {
        long startedAt = System.currentTimeMillis();
        try {
            sendEvent(emitter, "meta", Map.of("conversationId", conversationId.toString()));

            List<OpenAiChatModels.ChatMessage> history = conversationService.buildHistoryMessages(conversationId);
            conversationService.saveUserMessage(conversationId, question);
            AiQueryPipelineResult pipelineResult = aiQueryService.evaluateQuestion(question, history, context);

            if (pipelineResult instanceof AiQueryPipelineResult.Instant instant) {
                emitInstant(conversationId, question, context, emitter, instant, startedAt);
                return;
            }

            AiQueryPipelineResult.Llm llm = (AiQueryPipelineResult.Llm) pipelineResult;
            StringBuilder answerBuilder = new StringBuilder();
            try {
                openAiChatClient.streamGenerate(
                        llm.systemPrompt(),
                        llm.history(),
                        llm.userPrompt(),
                        token -> {
                            if (!StringUtils.hasText(token)) {
                                return;
                            }
                            answerBuilder.append(token);
                            sendEvent(emitter, "token", Map.of("text", token));
                        }
                );
            } catch (AppException exception) {
                if (isRecoverableAiInfrastructureError(exception)) {
                    emitInstant(
                            conversationId,
                            question,
                            context,
                            emitter,
                            new AiQueryPipelineResult.Instant(
                                    aiQueryService.finalizeLlmAnswer(
                                            question,
                                            chatbotConfigService.getFallbackMessage(),
                                            List.of()
                                    ).response(),
                                    AiChatResponseType.FALLBACK
                            ),
                            startedAt
                    );
                    return;
                }
                throw exception;
            }

            AiQueryService.QueryResult finalized = aiQueryService.finalizeLlmAnswer(
                    question,
                    answerBuilder.toString(),
                    llm.scoredChunks(),
                    llm.responseType(),
                    llm.suggestedTours()
            );
            conversationService.saveAssistantMessage(
                    conversationId,
                    finalized.response().answer(),
                    finalized.responseType(),
                    finalized.response().grounded()
            );
            queryLogService.log(
                    context,
                    question,
                    finalized.response(),
                    finalized.responseType(),
                    System.currentTimeMillis() - startedAt,
                    llm.toolCode()
            );
            sendDone(emitter, finalized.response());
            emitter.complete();
        } catch (Exception exception) {
            sendEvent(emitter, "error", Map.of(
                    "message",
                    exception.getMessage() != null ? exception.getMessage() : "Stream failed"
            ));
            emitter.completeWithError(exception);
        }
    }

    private void emitInstant(
            UUID conversationId,
            String question,
            AiQueryClientContext context,
            SseEmitter emitter,
            AiQueryPipelineResult.Instant instant,
            long startedAt) throws IOException {
        conversationService.saveAssistantMessage(
                conversationId,
                instant.response().answer(),
                instant.responseType(),
                instant.response().grounded()
        );
        queryLogService.log(
                context,
                question,
                instant.response(),
                instant.responseType(),
                System.currentTimeMillis() - startedAt
        );
        // Emit full answer as a token so UI still renders if "done" parsing fails mid-stream.
        // Prefer a single event (not char-by-char) to avoid UI truncation under React batching.
        String answer = instant.response().answer();
        if (StringUtils.hasText(answer)) {
            sendEvent(emitter, "token", Map.of("text", answer));
        }
        sendDone(emitter, instant.response());
        emitter.complete();
    }

    private void sendDone(SseEmitter emitter, AiQueryResponse response) throws IOException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("answer", response.answer());
        payload.put("grounded", response.grounded());
        payload.put("disclaimer", chatbotConfigService.getDisclaimer());
        List<Map<String, Object>> suggestedTours = toSuggestedTourPayload(response.suggestedTours());
        if (!suggestedTours.isEmpty()) {
            payload.put("suggestedTours", suggestedTours);
        }
        sendEvent(emitter, "done", payload);
    }

    private List<Map<String, Object>> toSuggestedTourPayload(List<AiSuggestedTour> tours) {
        if (tours == null || tours.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> rows = new java.util.ArrayList<>();
        for (AiSuggestedTour tour : tours) {
            if (tour == null || tour.id() == null || tour.name() == null) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", tour.id());
            row.put("name", tour.name());
            row.put("path", tour.path() != null ? tour.path() : "/tour-packages/" + tour.id());
            if (tour.priceFrom() != null) {
                row.put("priceFrom", tour.priceFrom());
            }
            if (tour.destination() != null) {
                row.put("destination", tour.destination());
            }
            rows.add(row);
        }
        return rows;
    }

    private void sendEvent(SseEmitter emitter, String eventName, Map<String, Object> payload) {
        try {
            // Explicit JSON media type — default text/plain can break Map payloads and frontend parsers.
            emitter.send(SseEmitter.event().name(eventName).data(payload, MediaType.APPLICATION_JSON));
        } catch (IOException exception) {
            throw new AppException("AI_STREAM_FAILED", "Failed to send stream event", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private boolean isRecoverableAiInfrastructureError(AppException exception) {
        return "AI_KB_NOT_LOADED".equals(exception.getCode())
                || "AI_SERVICE_UNAVAILABLE".equals(exception.getCode());
    }
}

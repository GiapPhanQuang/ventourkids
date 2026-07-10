package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.dto.AiSourceItem;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.model.AiQueryPipelineResult;
import com.ventourkids.features.aiassistant.model.RagRetrievalResult;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.integration.openai.OpenAiChatClient;
import com.ventourkids.integration.openai.OpenAiChatModels;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

/**
 * Orchestrates guardrails, intents, FAQ, RAG retrieval and grounded answer generation.
 */
@Service
@RequiredArgsConstructor
public class AiQueryService {
    private final RagRetrievalService ragRetrievalService;
    private final OpenAiChatClient openAiChatClient;
    private final AiPolicyService aiPolicyService;
    private final AiChatbotConfigService chatbotConfigService;
    private final AiFaqService faqService;
    private final AiChatIntentService chatIntentService;
    private final AiGuardrailService guardrailService;
    private final AiChatQueryLogService queryLogService;
    private final AiProperties aiProperties;

    public AiQueryResponse answerQuestion(String question, AiQueryClientContext context) {
        long startedAt = System.currentTimeMillis();
        ResolvedQuery resolved = resolveQuestion(question, List.of());
        AiQueryResponse response = toResponse(question, resolved);
        queryLogService.log(
                context,
                question,
                response,
                resolved.responseType(),
                System.currentTimeMillis() - startedAt
        );
        return response;
    }

    public AiQueryPipelineResult evaluateQuestion(
            String question,
            List<OpenAiChatModels.ChatMessage> history) {
        ResolvedQuery resolved = resolveQuestion(question, history);
        if (resolved.llmRequest() != null) {
            return resolved.llmRequest();
        }
        return new AiQueryPipelineResult.Instant(resolved.response(), resolved.responseType());
    }

    public QueryResult finalizeLlmAnswer(String question, String answer, List<ScoredChunk> scoredChunks) {
        String fallbackMessage = chatbotConfigService.getFallbackMessage();
        if (!StringUtils.hasText(answer)) {
            return new QueryResult(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
        }

        String trimmedAnswer = answer.trim();
        if (fallbackMessage.equals(trimmedAnswer) || AiConstants.FALLBACK_MESSAGE.equals(trimmedAnswer)) {
            return new QueryResult(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
        }

        boolean grounded = isGrounded(scoredChunks);
        return new QueryResult(
                new AiQueryResponse(
                        trimmedAnswer,
                        grounded,
                        grounded && aiPolicyService.showSourceReference() ? AiConstants.SOURCE_DISCLAIMER : null,
                        grounded && aiPolicyService.showSourceReference() ? toSources(scoredChunks) : List.of()
                ),
                grounded ? AiChatResponseType.RAG : AiChatResponseType.FALLBACK
        );
    }

    private AiQueryResponse toResponse(String question, ResolvedQuery resolved) {
        if (resolved.llmRequest() != null) {
            AiQueryPipelineResult.Llm llm = resolved.llmRequest();
            String answer = openAiChatClient.generate(llm.systemPrompt(), llm.userPrompt());
            return finalizeLlmAnswer(question, answer, llm.scoredChunks()).response();
        }
        return resolved.response();
    }

    private ResolvedQuery resolveQuestion(
            String question,
            List<OpenAiChatModels.ChatMessage> history) {
        if (!aiPolicyService.isChatbotEnabled()) {
            return instant(ungroundedResponse(AiConstants.CHATBOT_DISABLED_MESSAGE), AiChatResponseType.DISABLED);
        }

        if (guardrailService.isBlocked(question)) {
            return instant(
                    new AiQueryResponse(AiConstants.GUARDRAIL_MESSAGE, true, null, List.of()),
                    AiChatResponseType.GUARDRAIL
            );
        }

        Optional<AiChatIntentService.Intent> intent = chatIntentService.detect(question);
        if (intent.isPresent()) {
            return switch (intent.get()) {
                case GREETING -> instant(
                        new AiQueryResponse(chatbotConfigService.getWelcomeMessage(), true, null, List.of()),
                        AiChatResponseType.GREETING
                );
                case POLITE -> instant(
                        new AiQueryResponse(AiConstants.POLITE_MESSAGE, true, null, List.of()),
                        AiChatResponseType.POLITE
                );
                case THANKS -> instant(
                        new AiQueryResponse(AiConstants.THANKS_MESSAGE, true, null, List.of()),
                        AiChatResponseType.THANKS
                );
                case GOODBYE -> instant(
                        new AiQueryResponse(AiConstants.GOODBYE_MESSAGE, true, null, List.of()),
                        AiChatResponseType.GOODBYE
                );
            };
        }

        Optional<String> instantAnswer = faqService.findInstantAnswer(question);
        if (instantAnswer.isPresent()) {
            return instant(
                    new AiQueryResponse(instantAnswer.get(), true, null, List.of()),
                    AiChatResponseType.FAQ
            );
        }

        String fallbackMessage = chatbotConfigService.getFallbackMessage();
        RagRetrievalResult retrieval = ragRetrievalService.retrieveForGeneration(question);

        if (!retrieval.hasChunks()) {
            if (chatIntentService.isConversational(question)) {
                return conversationalLlm(question, history, fallbackMessage);
            }
            return instant(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
        }

        String context = ragRetrievalService.buildContext(retrieval.chunks());
        String systemPrompt = buildSystemPrompt(fallbackMessage);
        String userPrompt = buildUserPrompt(context, question);
        return new ResolvedQuery(
                null,
                AiChatResponseType.RAG,
                new AiQueryPipelineResult.Llm(systemPrompt, userPrompt, history, retrieval.chunks())
        );
    }

    private ResolvedQuery conversationalLlm(
            String question,
            List<OpenAiChatModels.ChatMessage> history,
            String fallbackMessage) {
        String systemPrompt = buildSystemPrompt(fallbackMessage) + """

                Bổ sung cho câu hỏi xã giao / lịch sự:
                - Trả lời ngắn gọn, thân thiện bằng tiếng Việt.
                - Không dùng câu fallback khi người dùng chỉ đang chào hỏi hoặc hỏi phép lịch sự.
                - Mời người dùng đặt câu hỏi cụ thể về VentourKids.
                """;
        String userPrompt = """
                Câu hỏi xã giao của người dùng (không có ngữ cảnh KB phù hợp):
                %s
                """.formatted(question.trim());
        return new ResolvedQuery(
                null,
                AiChatResponseType.RAG,
                new AiQueryPipelineResult.Llm(systemPrompt, userPrompt, history, List.of())
        );
    }

    private boolean isGrounded(List<ScoredChunk> scoredChunks) {
        if (scoredChunks == null || scoredChunks.isEmpty()) {
            return true;
        }
        double topScore = scoredChunks.stream()
                .mapToDouble(ScoredChunk::score)
                .max()
                .orElse(0d);
        return topScore >= aiProperties.retrieval().similarityThreshold();
    }

    private ResolvedQuery instant(AiQueryResponse response, AiChatResponseType responseType) {
        return new ResolvedQuery(response, responseType, null);
    }

    String buildUserPrompt(String context, String question) {
        return """
                Approved knowledge base context:
                %s

                User question:
                %s
                """.formatted(context, question.trim());
    }

    private AiQueryResponse ungroundedResponse(String answer) {
        String enriched = answer;
        if (StringUtils.hasText(answer) && !answer.contains(AiConstants.UNGROUNDED_GUIDANCE)) {
            enriched = answer.trim() + " " + AiConstants.UNGROUNDED_GUIDANCE;
        }
        return new AiQueryResponse(
                enriched,
                false,
                null,
                List.of()
        );
    }

    private List<AiSourceItem> toSources(List<ScoredChunk> scoredChunks) {
        return scoredChunks.stream()
                .map(scoredChunk -> new AiSourceItem(
                        scoredChunk.chunk().section(),
                        scoredChunk.chunk().question()
                ))
                .toList();
    }

    private String buildSystemPrompt(String fallbackMessage) {
        String languageInstruction = aiPolicyService.responseLanguage().equalsIgnoreCase("vi")
                ? "Luôn trả lời bằng tiếng Việt."
                : "Always answer in the language configured by admin policy.";

        String roleContextInstruction = aiPolicyService.roleBasedContextEnabled()
                ? "Chỉ áp dụng ngữ cảnh theo vai trò khi backend xác thực và cung cấp."
                : "Không dùng ngữ cảnh riêng theo vai trò. Mọi người dùng và khách dùng chung kho tri thức công khai.";

        return """
                %s

                Ràng buộc bắt buộc:
                - Ưu tiên trả lời dựa trên ngữ cảnh knowledge base được cung cấp trong user message.
                - Có thể diễn đạt lại (paraphrase) thông tin từ ngữ cảnh; không cần khớp từng chữ.
                - Không bịa thông tin ngoài ngữ cảnh.
                - Không đưa chẩn đoán y tế, tư vấn pháp lý hoặc khuyến nghị điều trị.
                - %s
                - %s
                - Chỉ dùng câu fallback sau khi ngữ cảnh thực sự không đủ cho câu hỏi thông tin cụ thể:
                %s
                """.formatted(
                chatbotConfigService.getSystemPrompt(),
                languageInstruction,
                roleContextInstruction,
                fallbackMessage
        );
    }

    public record QueryResult(AiQueryResponse response, AiChatResponseType responseType) {
    }

    private record ResolvedQuery(
            AiQueryResponse response,
            AiChatResponseType responseType,
            AiQueryPipelineResult.Llm llmRequest
    ) {
    }
}

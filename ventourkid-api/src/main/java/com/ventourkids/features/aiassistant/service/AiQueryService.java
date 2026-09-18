package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.dto.AiSourceItem;
import com.ventourkids.features.aiassistant.dto.AiSuggestedTour;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.model.AiQueryPipelineResult;
import com.ventourkids.features.aiassistant.model.RagRetrievalResult;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.features.aiassistant.tool.AiDataToolResult;
import com.ventourkids.features.aiassistant.tool.AiDataToolRouter;
import com.ventourkids.features.aiassistant.tool.AiTourSuggestionMapper;
import com.ventourkids.features.aiassistant.tool.ParentAssignedToursDataTool;
import com.ventourkids.features.aiassistant.tool.PublicTourDetailDataTool;
import com.ventourkids.features.aiassistant.tool.PublicTourSearchDataTool;
import com.ventourkids.features.aiassistant.tool.SchoolTourRequestDetailDataTool;
import com.ventourkids.features.aiassistant.tool.SchoolTourRequestSummaryDataTool;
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
    private final AiChatRoleService chatRoleService;
    private final AiProperties aiProperties;
    private final AiDataToolRouter dataToolRouter;

    public AiQueryResponse answerQuestion(String question, AiQueryClientContext context) {
        long startedAt = System.currentTimeMillis();
        ResolvedQuery resolved = resolveQuestion(question, List.of(), context);
        AiQueryResponse response = toResponse(question, resolved);
        queryLogService.log(
                context,
                question,
                response,
                resolved.responseType(),
                System.currentTimeMillis() - startedAt,
                resolved.toolCode()
        );
        return response;
    }

    public AiQueryPipelineResult evaluateQuestion(
            String question,
            List<OpenAiChatModels.ChatMessage> history,
            AiQueryClientContext context) {
        ResolvedQuery resolved = resolveQuestion(question, history, context);
        if (resolved.llmRequest() != null) {
            return resolved.llmRequest();
        }
        return new AiQueryPipelineResult.Instant(resolved.response(), resolved.responseType());
    }

    public QueryResult finalizeLlmAnswer(String question, String answer, List<ScoredChunk> scoredChunks) {
        return finalizeLlmAnswer(question, answer, scoredChunks, AiChatResponseType.RAG, List.of());
    }

    public QueryResult finalizeLlmAnswer(
            String question,
            String answer,
            List<ScoredChunk> scoredChunks,
            AiChatResponseType pipelineType) {
        return finalizeLlmAnswer(question, answer, scoredChunks, pipelineType, List.of());
    }

    public QueryResult finalizeLlmAnswer(
            String question,
            String answer,
            List<ScoredChunk> scoredChunks,
            AiChatResponseType pipelineType,
            List<AiSuggestedTour> suggestedTours) {
        String fallbackMessage = chatbotConfigService.getFallbackMessage();
        if (!StringUtils.hasText(answer)) {
            return new QueryResult(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
        }

        String trimmedAnswer = answer.trim();
        if (fallbackMessage.equals(trimmedAnswer) || AiConstants.FALLBACK_MESSAGE.equals(trimmedAnswer)) {
            return new QueryResult(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
        }

        List<AiSuggestedTour> safeSuggestions = suggestedTours == null ? List.of() : suggestedTours;
        if (pipelineType == AiChatResponseType.DATA_TOOL) {
            return new QueryResult(
                    new AiQueryResponse(trimmedAnswer, true, null, List.of(), safeSuggestions),
                    AiChatResponseType.DATA_TOOL
            );
        }

        boolean grounded = isGrounded(scoredChunks);
        return new QueryResult(
                new AiQueryResponse(
                        trimmedAnswer,
                        grounded,
                        grounded && aiPolicyService.showSourceReference() ? AiConstants.SOURCE_DISCLAIMER : null,
                        grounded && aiPolicyService.showSourceReference() ? toSources(scoredChunks) : List.of(),
                        List.of()
                ),
                grounded ? AiChatResponseType.RAG : AiChatResponseType.FALLBACK
        );
    }

    private AiQueryResponse toResponse(String question, ResolvedQuery resolved) {
        if (resolved.llmRequest() != null) {
            AiQueryPipelineResult.Llm llm = resolved.llmRequest();
            try {
                String answer = openAiChatClient.generate(llm.systemPrompt(), llm.userPrompt());
                return finalizeLlmAnswer(
                        question,
                        answer,
                        llm.scoredChunks(),
                        llm.responseType(),
                        llm.suggestedTours()
                ).response();
            } catch (AppException exception) {
                if (isRecoverableAiInfrastructureError(exception)) {
                    return ungroundedResponse(chatbotConfigService.getFallbackMessage());
                }
                throw exception;
            }
        }
        return resolved.response();
    }

    private ResolvedQuery resolveQuestion(
            String question,
            List<OpenAiChatModels.ChatMessage> history,
            AiQueryClientContext context) {
        AiQueryClientContext safeContext = context != null ? context : AiQueryClientContext.anonymous("unknown");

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
                        new AiQueryResponse(chatbotConfigService.getWelcomeMessage(safeContext), true, null, List.of()),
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

        Optional<AiDataToolResult> dataToolResult = dataToolRouter.route(question, safeContext);
        if (dataToolResult.isPresent()) {
            AiDataToolResult toolResult = dataToolResult.get();
            List<AiSuggestedTour> suggestedTours = AiTourSuggestionMapper.from(toolResult);
            // Backend-rendered lists must skip LLM paraphrase — models often collapse numbered lines.
            if (toolResult.hasFormattedAnswer()) {
                return new ResolvedQuery(
                        new AiQueryResponse(
                                toolResult.formattedAnswer().trim(),
                                true,
                                null,
                                List.of(),
                                suggestedTours
                        ),
                        AiChatResponseType.DATA_TOOL,
                        null,
                        toolResult.toolCode()
                );
            }
            return dataToolLlm(question, history, toolResult, suggestedTours, safeContext);
        }

        Optional<String> instantAnswer = Optional.empty();
        boolean roleBased = aiPolicyService.roleBasedContextEnabled(safeContext);
        boolean roleCapabilityQuestion = chatRoleService.isRoleCapabilityQuestion(question);
        String fallbackMessage = chatbotConfigService.getFallbackMessage();

        if (roleCapabilityQuestion && roleBased && safeContext.audience() != com.ventourkids.features.aiassistant.model.AiChatAudience.GUEST) {
            Optional<String> capabilityAnswer = chatRoleService.directCapabilityAnswer(safeContext.audience());
            if (capabilityAnswer.isPresent()) {
                return instant(
                        new AiQueryResponse(capabilityAnswer.get(), true, null, List.of()),
                        AiChatResponseType.FAQ
                );
            }
        }

        if (!roleBased || !roleCapabilityQuestion) {
            try {
                instantAnswer = faqService.findInstantAnswer(question);
            } catch (AppException exception) {
                if (isRecoverableAiInfrastructureError(exception)) {
                    return instant(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
                }
                throw exception;
            }
        }
        if (instantAnswer.isPresent()) {
            return instant(
                    new AiQueryResponse(instantAnswer.get(), true, null, List.of()),
                    AiChatResponseType.FAQ
            );
        }

        String retrievalQuestion = chatRoleService.rewriteForRoleRetrieval(
                question,
                safeContext.audience(),
                roleBased
        ).orElse(question);
        RagRetrievalResult retrieval;
        try {
            retrieval = ragRetrievalService.retrieveForGeneration(retrievalQuestion, safeContext);
        } catch (AppException exception) {
            if (isRecoverableAiInfrastructureError(exception)) {
                return instant(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
            }
            throw exception;
        }

        if (!retrieval.hasChunks()) {
            if (chatIntentService.isConversational(question) && !roleCapabilityQuestion) {
                return conversationalLlm(question, history, fallbackMessage, safeContext);
            }
            return instant(ungroundedResponse(fallbackMessage), AiChatResponseType.FALLBACK);
        }

        String ragContext = ragRetrievalService.buildContext(retrieval.chunks());
        String systemPrompt = buildSystemPrompt(fallbackMessage, safeContext);
        String userPrompt = buildUserPrompt(ragContext, question, safeContext, roleBased);
        return new ResolvedQuery(
                null,
                AiChatResponseType.RAG,
                new AiQueryPipelineResult.Llm(systemPrompt, userPrompt, history, retrieval.chunks()),
                null
        );
    }

    private ResolvedQuery dataToolLlm(
            String question,
            List<OpenAiChatModels.ChatMessage> history,
            AiDataToolResult toolResult,
            List<AiSuggestedTour> suggestedTours,
            AiQueryClientContext context) {
        String fallbackMessage = chatbotConfigService.getFallbackMessage();
        String systemPrompt = buildSystemPrompt(fallbackMessage, context) + """

                Bổ sung cho câu trả lời từ data tool đã được backend xác minh:
                - Chỉ diễn đạt lại các số liệu/facts trong user message; không bịa thêm.
                - Ghi rõ đây là số liệu tại thời điểm truy vấn; nếu facts có phạm vi theo vai trò thì chỉ áp dụng cho tài khoản đang đăng nhập.
                - Không đề cập SQL, database hay cơ chế nội bộ.
                - Không tiết lộ email, số điện thoại, mã UUID, hay dữ liệu của người dùng/học sinh khác.
                - Khi trình bày danh sách đánh số, MỖI mục phải nằm trên một dòng riêng.
                - Bắt buộc có ký tự xuống dòng trước mục kế tiếp (ví dụ trước "2.", "3.", ...).
                - Nếu một mục có thêm dòng phụ (điểm đến, giá, trạng thái...), đặt dòng phụ ở dòng mới bắt đầu bằng "  - ".
                - Không gộp hai mục vào cùng một dòng dưới bất kỳ hình thức nào.
                """
                + dataToolPrivacyInstruction(toolResult.toolCode());
        String userPrompt = """
                Dữ liệu đã được backend truy vấn an toàn (tool=%s):
                %s

                Câu hỏi người dùng:
                %s
                """.formatted(toolResult.toolCode(), toolResult.factsSummary(), question.trim());
        return new ResolvedQuery(
                null,
                AiChatResponseType.DATA_TOOL,
                new AiQueryPipelineResult.Llm(
                        systemPrompt,
                        userPrompt,
                        history,
                        List.of(),
                        AiChatResponseType.DATA_TOOL,
                        toolResult.toolCode(),
                        suggestedTours
                ),
                toolResult.toolCode()
        );
    }

    private ResolvedQuery conversationalLlm(
            String question,
            List<OpenAiChatModels.ChatMessage> history,
            String fallbackMessage,
            AiQueryClientContext context) {
        String systemPrompt = buildSystemPrompt(fallbackMessage, context) + """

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
                new AiQueryPipelineResult.Llm(systemPrompt, userPrompt, history, List.of()),
                null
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

    private boolean isRecoverableAiInfrastructureError(AppException exception) {
        return "AI_KB_NOT_LOADED".equals(exception.getCode())
                || "AI_SERVICE_UNAVAILABLE".equals(exception.getCode());
    }

    private ResolvedQuery instant(AiQueryResponse response, AiChatResponseType responseType) {
        return new ResolvedQuery(response, responseType, null, null);
    }

    private String dataToolPrivacyInstruction(String toolCode) {
        if (ParentAssignedToursDataTool.CODE.equals(toolCode)) {
            return """
                    
                    Tool phụ huynh — bảo mật:
                    - Chỉ nói về tour của con đã liên kết trong facts; không suy đoán tour trường khác.
                    - Có thể dùng tên hiển thị con trong facts; không nhắc mã định danh nội bộ.
                    """;
        }
        if (SchoolTourRequestSummaryDataTool.CODE.equals(toolCode)) {
            return """
                    
                    Tool đại diện trường — bảo mật:
                    - Chỉ tổng hợp yêu cầu booking của trường đang đăng nhập; không so sánh trường khác.
                    """;
        }
        if (SchoolTourRequestDetailDataTool.CODE.equals(toolCode)) {
            return """
                    
                    Tool chi tiết yêu cầu trường — bảo mật:
                    - Chỉ dùng danh sách request trong facts; không suy diễn trạng thái ngoài dữ liệu trả về.
                    - Không tiết lộ mã nội bộ, thông tin liên hệ, hoặc dữ liệu booking của trường khác.
                    """;
        }
        if (PublicTourSearchDataTool.CODE.equals(toolCode) || PublicTourDetailDataTool.CODE.equals(toolCode)) {
            return """
                    
                    Tool tra cứu tour công khai:
                    - Chỉ trình bày thông tin từ catalog PUBLISHED (tên tour, mô tả, giá niêm yết, lịch trình tóm tắt).
                    - Không suy luận tồn chỗ, hợp đồng, hoặc dữ liệu vận hành nội bộ.
                    - Khi liệt kê nhiều tour, dùng format cố định:
                      1. **Tên tour**
                         - Điểm đến: ...
                         - Giá từ: ...
                    - Bắt buộc có một dòng trống giữa hai mục liên tiếp để tránh dính số thứ tự.
                    """;
        }
        return """
                
                Tool công khai — chỉ số lượng gói tour PUBLISHED; không suy đoán booking nội bộ.
                """;
    }

    String buildUserPrompt(String context, String question) {
        return buildUserPrompt(context, question, null, false);
    }

    String buildUserPrompt(
            String context,
            String question,
            AiQueryClientContext clientContext,
            boolean roleBased) {
        String roleLine = roleBased && clientContext != null
                ? "Active user audience: " + chatRoleService.audienceLabel(clientContext.audience()) + ".\n"
                : "";
        return """
                Approved knowledge base context:
                %s

                %sUser question:
                %s
                """.formatted(context, roleLine, question.trim());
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

    private String buildSystemPrompt(String fallbackMessage, AiQueryClientContext context) {
        String languageInstruction = aiPolicyService.responseLanguage().equalsIgnoreCase("vi")
                ? "Luôn trả lời bằng tiếng Việt."
                : "Always answer in the language configured by admin policy.";

        String roleContextInstruction = aiPolicyService.roleBasedContextEnabled(context)
                ? chatRoleService.buildRolePrompt(context.audience())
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
            AiQueryPipelineResult.Llm llmRequest,
            String toolCode
    ) {
    }
}

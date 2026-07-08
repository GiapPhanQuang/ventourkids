package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.dto.AiSourceItem;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.integration.openai.OpenAiChatClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

/**
 * Orchestrates FAQ instant answers, RAG retrieval and grounded answer generation.
 */
@Service
@RequiredArgsConstructor
public class AiQueryService {
    private final RagRetrievalService ragRetrievalService;
    private final OpenAiChatClient openAiChatClient;
    private final AiPolicyService aiPolicyService;
    private final AiChatbotConfigService chatbotConfigService;
    private final AiFaqService faqService;

    public AiQueryResponse answerQuestion(String question) {
        if (!aiPolicyService.isChatbotEnabled()) {
            return ungroundedResponse(AiConstants.CHATBOT_DISABLED_MESSAGE);
        }

        Optional<String> instantAnswer = faqService.findInstantAnswer(question);
        if (instantAnswer.isPresent()) {
            return new AiQueryResponse(instantAnswer.get(), true, null, List.of());
        }

        String fallbackMessage = chatbotConfigService.getFallbackMessage();

        List<ScoredChunk> scoredChunks = ragRetrievalService.retrieve(question);
        if (scoredChunks.isEmpty()) {
            return ungroundedResponse(fallbackMessage);
        }

        String context = ragRetrievalService.buildContext(scoredChunks);
        String systemPrompt = buildSystemPrompt(fallbackMessage);
        String userPrompt = """
                Approved knowledge base context:
                %s

                User question:
                %s
                """.formatted(context, question.trim());

        String answer = openAiChatClient.generate(systemPrompt, userPrompt);
        if (!StringUtils.hasText(answer)) {
            return ungroundedResponse(fallbackMessage);
        }

        String trimmedAnswer = answer.trim();
        if (fallbackMessage.equals(trimmedAnswer) || AiConstants.FALLBACK_MESSAGE.equals(trimmedAnswer)) {
            return ungroundedResponse(fallbackMessage);
        }

        return new AiQueryResponse(
                trimmedAnswer,
                true,
                aiPolicyService.showSourceReference() ? AiConstants.SOURCE_DISCLAIMER : null,
                aiPolicyService.showSourceReference() ? toSources(scoredChunks) : List.of()
        );
    }

    private AiQueryResponse ungroundedResponse(String answer) {
        return new AiQueryResponse(
                answer,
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
                ? "Always answer in Vietnamese."
                : "Always answer in the language configured by admin policy.";

        String roleContextInstruction = aiPolicyService.roleBasedContextEnabled()
                ? "Role-based context may be applied only when provided by backend authorization."
                : "Do not rely on role-based private context. Treat all users and guests with the same public knowledge base.";

        return """
                You are the VentourKids AI Assistant.
                Answer ONLY using the approved knowledge base context provided below.
                Do not use outside knowledge.
                Do not invent facts.
                %s
                %s
                If the context does not contain enough information to answer the question, respond exactly with:
                %s
                """.formatted(languageInstruction, roleContextInstruction, fallbackMessage);
    }
}

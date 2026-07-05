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

/**
 * Orchestrates RAG retrieval and grounded answer generation.
 */
@Service
@RequiredArgsConstructor
public class AiQueryService {
    private static final String SYSTEM_PROMPT = """
            You are the VentourKids AI Assistant.
            Answer ONLY using the approved knowledge base context provided below.
            Do not use outside knowledge.
            Do not invent facts.
            If the context does not contain enough information to answer the question, respond exactly with:
            Sorry, I cannot find this information in the VentourKids knowledge base.
            """;

    private final RagRetrievalService ragRetrievalService;
    private final OpenAiChatClient openAiChatClient;

    public AiQueryResponse answerQuestion(String question) {
        List<ScoredChunk> scoredChunks = ragRetrievalService.retrieve(question);
        if (scoredChunks.isEmpty()) {
            return ungroundedResponse(AiConstants.FALLBACK_MESSAGE);
        }

        String context = ragRetrievalService.buildContext(scoredChunks);
        String userPrompt = """
                Approved knowledge base context:
                %s

                User question:
                %s
                """.formatted(context, question.trim());

        String answer = openAiChatClient.generate(SYSTEM_PROMPT, userPrompt);
        if (!StringUtils.hasText(answer)) {
            return ungroundedResponse(AiConstants.FALLBACK_MESSAGE);
        }

        String trimmedAnswer = answer.trim();
        if (AiConstants.FALLBACK_MESSAGE.equals(trimmedAnswer)) {
            return ungroundedResponse(trimmedAnswer);
        }

        return new AiQueryResponse(
                trimmedAnswer,
                true,
                AiConstants.SOURCE_DISCLAIMER,
                toSources(scoredChunks)
        );
    }

    private AiQueryResponse ungroundedResponse(String answer) {
        return new AiQueryResponse(
                answer,
                false,
                AiConstants.UNGROUNDED_GUIDANCE,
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
}

package com.ventourkids.features.aiassistant.model;

import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.dto.AiSuggestedTour;
import com.ventourkids.integration.openai.OpenAiChatModels;

import java.util.List;

public sealed interface AiQueryPipelineResult permits AiQueryPipelineResult.Instant, AiQueryPipelineResult.Llm {
    record Instant(AiQueryResponse response, AiChatResponseType responseType) implements AiQueryPipelineResult {
    }

    record Llm(
            String systemPrompt,
            String userPrompt,
            List<OpenAiChatModels.ChatMessage> history,
            List<ScoredChunk> scoredChunks,
            AiChatResponseType responseType,
            String toolCode,
            List<AiSuggestedTour> suggestedTours
    ) implements AiQueryPipelineResult {
        public Llm {
            suggestedTours = suggestedTours == null ? List.of() : List.copyOf(suggestedTours);
        }

        public Llm(
                String systemPrompt,
                String userPrompt,
                List<OpenAiChatModels.ChatMessage> history,
                List<ScoredChunk> scoredChunks) {
            this(systemPrompt, userPrompt, history, scoredChunks, AiChatResponseType.RAG, null, List.of());
        }

        public Llm(
                String systemPrompt,
                String userPrompt,
                List<OpenAiChatModels.ChatMessage> history,
                List<ScoredChunk> scoredChunks,
                AiChatResponseType responseType) {
            this(systemPrompt, userPrompt, history, scoredChunks, responseType, null, List.of());
        }

        public Llm(
                String systemPrompt,
                String userPrompt,
                List<OpenAiChatModels.ChatMessage> history,
                List<ScoredChunk> scoredChunks,
                AiChatResponseType responseType,
                String toolCode) {
            this(systemPrompt, userPrompt, history, scoredChunks, responseType, toolCode, List.of());
        }
    }
}

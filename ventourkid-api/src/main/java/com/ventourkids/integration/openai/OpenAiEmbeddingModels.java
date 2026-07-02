package com.ventourkids.integration.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * JSON models for OpenAI Embeddings API.
 */
final class OpenAiEmbeddingModels {
    private OpenAiEmbeddingModels() {
    }

    record EmbeddingRequest(
            String model,
            String input
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EmbeddingResponse(
            List<EmbeddingData> data
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EmbeddingData(
            List<Double> embedding,
            int index
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErrorResponse(
            ErrorBody error
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErrorBody(
            String message,
            String type,
            String code
    ) {
    }
}

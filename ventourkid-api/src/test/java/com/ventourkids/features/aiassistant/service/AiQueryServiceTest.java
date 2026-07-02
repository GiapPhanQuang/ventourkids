package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.integration.openai.OpenAiChatClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiQueryServiceTest {

    @Mock
    private RagRetrievalService ragRetrievalService;

    @Mock
    private OpenAiChatClient openAiChatClient;

    @InjectMocks
    private AiQueryService aiQueryService;

    @Test
    void answerQuestion_returnsUngroundedFallbackWhenNoChunksRetrieved() {
        when(ragRetrievalService.retrieve("unknown question")).thenReturn(List.of());

        AiQueryResponse response = aiQueryService.answerQuestion("unknown question");

        assertEquals(AiConstants.FALLBACK_MESSAGE, response.answer());
        assertFalse(response.grounded());
        assertEquals(AiConstants.UNGROUNDED_GUIDANCE, response.sourceDisclaimer());
        assertTrue(response.sources().isEmpty());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
    }

    @Test
    void answerQuestion_returnsGroundedResponseWithSources() {
        KnowledgeChunk chunk = new KnowledgeChunk(
                "about-001",
                "About VentourKids",
                List.of("guest"),
                "What is VentourKids?",
                "An experiential learning platform.",
                "context",
                false
        );
        when(ragRetrievalService.retrieve("What is VentourKids?"))
                .thenReturn(List.of(new ScoredChunk(chunk, 0.92d)));
        when(ragRetrievalService.buildContext(any())).thenReturn("context");
        when(openAiChatClient.generate(anyString(), contains("What is VentourKids?")))
                .thenReturn("VentourKids is an experiential learning platform.");

        AiQueryResponse response = aiQueryService.answerQuestion("What is VentourKids?");

        assertTrue(response.grounded());
        assertEquals(AiConstants.SOURCE_DISCLAIMER, response.sourceDisclaimer());
        assertEquals(1, response.sources().size());
        assertEquals("About VentourKids", response.sources().get(0).section());
        assertEquals("What is VentourKids?", response.sources().get(0).question());
    }
}

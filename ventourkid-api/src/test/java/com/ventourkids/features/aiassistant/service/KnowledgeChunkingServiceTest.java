package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeDocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KnowledgeChunkingServiceTest {

    private KnowledgeChunkingService chunkingService;

    @BeforeEach
    void setUp() {
        AiProperties properties = new AiProperties(
                new AiProperties.KnowledgeBase("classpath:ai/test-knowledge-base.md", true, "./data/ai-knowledge"),
                new AiProperties.Retrieval(5, 0.38, 0.18, 0.12, 0.70, 500),
                new AiProperties.Cache(false, "./data/ai-knowledge-vectors.json"),
                new AiProperties.RateLimit(30, 60)
        );
        AiKnowledgeDocumentRepository knowledgeDocumentRepository = mock(AiKnowledgeDocumentRepository.class);
        when(knowledgeDocumentRepository.findAllByActiveTrueOrderByCreatedAtDesc()).thenReturn(List.of());
        chunkingService = new KnowledgeChunkingService(properties, new DefaultResourceLoader(), knowledgeDocumentRepository);
    }

    @Test
    void loadApprovedChunks_parsesRealFaqAndExcludesPlaceholders() {
        List<KnowledgeChunk> chunks = chunkingService.loadApprovedChunks();

        assertEquals(1, chunks.size());
        KnowledgeChunk chunk = chunks.get(0);
        assertEquals("What is VentourKids?", chunk.question());
        assertTrue(chunk.answer().contains("experiential learning"));
        assertFalse(chunk.placeholder());
        assertEquals("About VentourKids", chunk.section());
    }

    @Test
    void parseMarkdown_excludesPlaceholderExtendedFaq() {
        List<String> lines = List.of(
                "# Parent FAQ",
                "## Q: Can I view attendance?",
                "**A:** Yes.",
                "# Extended Frequently Asked Questions",
                "## Q1: Sample Question 1",
                "**A:** This is a placeholder answer representing approved VentourKids knowledge."
        );

        List<KnowledgeChunk> chunks = chunkingService.parseMarkdown(lines);

        assertEquals(1, chunks.size());
        assertEquals("Can I view attendance?", chunks.get(0).question());
    }
}

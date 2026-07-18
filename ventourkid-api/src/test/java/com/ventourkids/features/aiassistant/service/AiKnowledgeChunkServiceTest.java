package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.CreateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.ventourkids.features.aiassistant.event.AiKnowledgeReindexEvent;

@ExtendWith(MockitoExtension.class)
class AiKnowledgeChunkServiceTest {

    @Mock
    private AiKnowledgeChunkRepository chunkRepository;

    @Mock
    private KnowledgeChunkingService chunkingService;

    @Mock
    private AiProperties aiProperties;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private AiKnowledgeChunkService knowledgeChunkService;

    @BeforeEach
    void setUp() {
        KnowledgeChunkAudienceCodec audienceCodec = new KnowledgeChunkAudienceCodec(new com.fasterxml.jackson.databind.ObjectMapper());
        knowledgeChunkService = new AiKnowledgeChunkService(
                chunkRepository,
                audienceCodec,
                chunkingService,
                aiProperties,
                eventPublisher
        );
    }

    private void stubKnowledgeBaseProperties() {
        when(aiProperties.knowledgeBase()).thenReturn(
                new AiProperties.KnowledgeBase("classpath:ai/test-knowledge-base.md", true, "./data/ai-knowledge")
        );
    }

    @Test
    void ensureSeededFromClasspath_insertsWhenTableEmpty() {
        stubKnowledgeBaseProperties();
        when(chunkRepository.count()).thenReturn(0L);
        when(chunkRepository.existsByChunkKey(any())).thenReturn(false);
        when(chunkingService.loadClasspathMarkdownChunks()).thenReturn(List.of(
                new KnowledgeChunk(
                        "about-001",
                        "About VentourKids",
                        List.of("guest"),
                        "What is VentourKids?",
                        "An experiential learning platform.",
                        "context",
                        false
                )
        ));

        int seeded = knowledgeChunkService.ensureSeededFromClasspath();

        assertEquals(1, seeded);
        verify(chunkRepository).save(any(AiKnowledgeChunk.class));
    }

    @Test
    void ensureSeededFromClasspath_skipsWhenChunksExist() {
        when(chunkRepository.count()).thenReturn(3L);

        int seeded = knowledgeChunkService.ensureSeededFromClasspath();

        assertEquals(0, seeded);
        verify(chunkRepository, never()).save(any());
    }

    @Test
    void create_persistsChunkAndPublishesForceReindex() {
        when(chunkRepository.existsByChunkKey("parent-faq-001")).thenReturn(false);
        when(chunkRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        knowledgeChunkService.create(
                null,
                new CreateAiKnowledgeChunkRequest(
                        "parent-faq-001",
                        "Parent FAQ",
                        List.of("parent"),
                        "Phụ huynh làm gì?",
                        "Theo dõi con.",
                        true,
                        false,
                        1
                )
        );

        verify(chunkRepository).flush();
        ArgumentCaptor<AiKnowledgeReindexEvent> eventCaptor = ArgumentCaptor.forClass(AiKnowledgeReindexEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertTrue(eventCaptor.getValue().force());
        ArgumentCaptor<AiKnowledgeChunk> captor = ArgumentCaptor.forClass(AiKnowledgeChunk.class);
        verify(chunkRepository).save(captor.capture());
        assertEquals("parent-faq-001", captor.getValue().getChunkKey());
    }

    @Test
    void loadApprovedKnowledgeChunks_mapsEnabledRows() {
        stubKnowledgeBaseProperties();
        AiKnowledgeChunk entity = new AiKnowledgeChunk();
        entity.setChunkKey("guest-faq-001");
        entity.setSection("Guest FAQ");
        entity.setAudience("[\"guest\"]");
        entity.setQuestion("Khách xem được gì?");
        entity.setAnswer("Trang chủ.");
        entity.setEnabled(true);
        entity.setPlaceholder(false);

        when(chunkRepository.findAllByEnabledTrueOrderBySortOrderAscSectionAscQuestionAsc())
                .thenReturn(List.of(entity));

        List<KnowledgeChunk> chunks = knowledgeChunkService.loadApprovedKnowledgeChunks();

        assertEquals(1, chunks.size());
        assertTrue(chunks.get(0).content().contains("Khách xem được gì?"));
    }
}

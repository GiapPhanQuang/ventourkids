package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.config.AiPropertiesTestSupport;
import com.ventourkids.features.aiassistant.dto.CreateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
    private ApplicationEventPublisher eventPublisher;

    private AiKnowledgeChunkService knowledgeChunkService;

    @BeforeEach
    void setUp() {
        KnowledgeChunkAudienceCodec audienceCodec = new KnowledgeChunkAudienceCodec(new ObjectMapper());
        knowledgeChunkService = new AiKnowledgeChunkService(
                chunkRepository,
                audienceCodec,
                chunkingService,
                AiPropertiesTestSupport.defaults(),
                eventPublisher
        );
    }

    @Test
    void ensureSeededFromClasspath_insertsWhenTableEmpty() {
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
    void create_persistsChunkAndPublishesChunkScopedReindex() {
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
        assertEquals(AiKnowledgeReindexEvent.Scope.CHUNK_KEY, eventCaptor.getValue().scope());
        assertEquals("parent-faq-001", eventCaptor.getValue().chunkKey());
        ArgumentCaptor<AiKnowledgeChunk> captor = ArgumentCaptor.forClass(AiKnowledgeChunk.class);
        verify(chunkRepository).save(captor.capture());
        assertEquals("parent-faq-001", captor.getValue().getChunkKey());
    }

    @Test
    void normalizeSourceRef_slugsFilename() {
        assertEquals("parent-faq", AiKnowledgeChunkService.normalizeSourceRef("Parent_FAQ.md"));
        assertEquals("parent-faq", AiKnowledgeChunkService.normalizeSourceRef("parent-faq"));
    }

    @Test
    void importFromMarkdown_replacesSameSourceAndPublishesSourceScopedReindex() {
        when(chunkingService.parseMarkdown(any(), any())).thenReturn(List.of(
                new KnowledgeChunk("c1", "Sec", List.of("guest"), "Q?", "A.", "content", false)
        ));
        AiKnowledgeChunk old = new AiKnowledgeChunk();
        old.setChunkKey("import-parent-faq-old");
        when(chunkRepository.findBySourceRef("parent-faq")).thenReturn(List.of(old));
        when(chunkRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        int imported = knowledgeChunkService.importFromMarkdown(
                List.of("# Sec", "Q: Q?", "A: A."),
                "Sec",
                "Parent_FAQ.md",
                null
        );

        assertEquals(1, imported);
        verify(chunkRepository).deleteBySourceRef("parent-faq");
        ArgumentCaptor<AiKnowledgeReindexEvent> eventCaptor = ArgumentCaptor.forClass(AiKnowledgeReindexEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(AiKnowledgeReindexEvent.Scope.SOURCE_REF, eventCaptor.getValue().scope());
        assertEquals("parent-faq", eventCaptor.getValue().sourceRef());
        assertEquals(List.of("import-parent-faq-old"), eventCaptor.getValue().removedChunkKeys());
    }

    @Test
    void loadApprovedKnowledgeChunks_mapsEnabledRows() {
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

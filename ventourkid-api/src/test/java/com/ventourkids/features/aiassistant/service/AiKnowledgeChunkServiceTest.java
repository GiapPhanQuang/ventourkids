package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.config.AiPropertiesTestSupport;
import com.ventourkids.features.aiassistant.dto.CreateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.event.AiKnowledgeReindexEvent;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.DefaultResourceLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
    void importFromMarkdown_realGuideFileProducesUniqueKeysUnder64() throws Exception {
        KnowledgeChunkingService realChunking = new KnowledgeChunkingService(
                AiPropertiesTestSupport.defaults(),
                new DefaultResourceLoader()
        );
        // Rebind service with real chunking parser
        knowledgeChunkService = new AiKnowledgeChunkService(
                chunkRepository,
                new KnowledgeChunkAudienceCodec(new ObjectMapper()),
                realChunking,
                AiPropertiesTestSupport.defaults(),
                eventPublisher
        );

        Path guide = Path.of("..", "..", "02-Requirement", "VentourKids_Huong_Dan_Su_Dung_Theo_Vai_Tro.md")
                .toAbsolutePath()
                .normalize();
        assumeTrue(Files.exists(guide), "Guide markdown missing: " + guide);

        List<String> lines = Files.readAllLines(guide);
        String sourceRef = "VentourKids_Huong_Dan_Su_Dung_Theo_Vai_Tro.md";
        String normalized = AiKnowledgeChunkService.normalizeSourceRef(sourceRef);
        when(chunkRepository.findBySourceRef(normalized)).thenReturn(List.of());
        when(chunkRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        int imported = knowledgeChunkService.importFromMarkdown(lines, null, sourceRef, null);

        assertTrue(imported > 20, "expected many Q/A chunks, got " + imported);
        ArgumentCaptor<AiKnowledgeChunk> captor = ArgumentCaptor.forClass(AiKnowledgeChunk.class);
        verify(chunkRepository, times(imported)).save(captor.capture());
        List<String> keys = captor.getAllValues().stream().map(AiKnowledgeChunk::getChunkKey).toList();
        assertEquals(imported, keys.stream().distinct().count(), "chunk_key collisions after truncate");
        assertTrue(keys.stream().allMatch(key -> key.length() <= 64));
    }

    @Test
    void importFromMarkdown_longSourceRefKeepsUniqueChunkKeys() {
        String longSectionSlug = "ventourkids-huong-dan-su-dung-theo-vai-tro";
        when(chunkingService.parseMarkdown(any(), any())).thenReturn(List.of(
                new KnowledgeChunk(longSectionSlug + "-001", "Sec", List.of("guest"), "Q1?", "A1.", "c1", false),
                new KnowledgeChunk(longSectionSlug + "-002", "Sec", List.of("guest"), "Q2?", "A2.", "c2", false),
                new KnowledgeChunk(longSectionSlug + "-003", "Sec", List.of("guest"), "Q3?", "A3.", "c3", false)
        ));
        when(chunkRepository.findBySourceRef(longSectionSlug)).thenReturn(List.of());
        when(chunkRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        int imported = knowledgeChunkService.importFromMarkdown(
                List.of("## Q1: Q1?", "**A:** A1."),
                null,
                "VentourKids_Huong_Dan_Su_Dung_Theo_Vai_Tro.md",
                null
        );

        assertEquals(3, imported);
        ArgumentCaptor<AiKnowledgeChunk> captor = ArgumentCaptor.forClass(AiKnowledgeChunk.class);
        verify(chunkRepository, times(3)).save(captor.capture());
        List<String> keys = captor.getAllValues().stream().map(AiKnowledgeChunk::getChunkKey).toList();
        assertEquals(3, keys.stream().distinct().count());
        assertTrue(keys.stream().allMatch(key -> key.length() <= 64));
        assertTrue(keys.stream().anyMatch(key -> key.endsWith("001") || key.contains("001")));
        assertTrue(keys.stream().anyMatch(key -> key.endsWith("002") || key.contains("002")));
        assertTrue(keys.stream().anyMatch(key -> key.endsWith("003") || key.contains("003")));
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
        verify(chunkRepository, times(2)).flush();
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

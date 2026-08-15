package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiPropertiesTestSupport;
import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.store.AiVectorStoreMode;
import com.ventourkids.features.aiassistant.store.AiVectorStoreModeResolver;
import com.ventourkids.features.aiassistant.store.InMemoryVectorStore;
import com.ventourkids.features.aiassistant.store.KnowledgeChunkEmbeddingRepository;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import com.ventourkids.integration.openai.OpenAiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeBaseIndexerPartialReindexTest {

    @Mock
    private KnowledgeChunkingService chunkingService;
    @Mock
    private AiKnowledgeChunkService knowledgeChunkService;
    @Mock
    private OpenAiEmbeddingClient embeddingClient;
    @Mock
    private InMemoryVectorStore inMemoryVectorStore;
    @Mock
    private VectorSnapshotService vectorSnapshotService;
    @Mock
    private AiVectorStoreModeResolver vectorStoreModeResolver;
    @Mock
    private KnowledgeChunkEmbeddingRepository embeddingRepository;

    private final OpenAiProperties openAiProperties = new OpenAiProperties(
            "test-key",
            "https://api.openai.com",
            "text-embedding-3-small",
            "gpt-4o-mini",
            30
    );

    private KnowledgeBaseIndexer indexer;

    @BeforeEach
    void setUp() {
        indexer = new KnowledgeBaseIndexer(
                chunkingService,
                knowledgeChunkService,
                embeddingClient,
                inMemoryVectorStore,
                openAiProperties,
                AiPropertiesTestSupport.defaults(),
                vectorSnapshotService,
                vectorStoreModeResolver,
                embeddingRepository
        );
    }

    @Test
    void reindexChunkKey_embedsOnlyThatChunk_inMemoryMode() {
        KnowledgeChunk chunk = sampleChunk("parent-001");
        when(knowledgeChunkService.loadIndexableChunkByKey("parent-001")).thenReturn(Optional.of(chunk));
        when(knowledgeChunkService.loadApprovedKnowledgeChunks()).thenReturn(List.of(chunk));
        when(vectorSnapshotService.computeContentHash(anyList())).thenReturn("hash-1");
        when(vectorStoreModeResolver.resolve(anyInt())).thenReturn(AiVectorStoreMode.MEMORY);
        when(embeddingClient.embedAll(anyList())).thenReturn(List.of(new float[]{0.1f, 0.2f}));

        indexer.reindexChunkKey("parent-001");

        verify(embeddingClient).embedAll(List.of(chunk.content()));
        verify(inMemoryVectorStore).upsertPartial(anyList());
        verify(embeddingRepository, never()).saveEmbeddings(anyList(), anyString(), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reindexBySourceRef_embedsSourceChunks_andRemovesStaleKeys_pgvector() {
        KnowledgeChunk chunk = sampleChunk("import-parent-faq-001");
        when(knowledgeChunkService.loadIndexableChunksBySourceRef("parent-faq")).thenReturn(List.of(chunk));
        when(knowledgeChunkService.loadApprovedKnowledgeChunks()).thenReturn(List.of(chunk));
        when(vectorSnapshotService.computeContentHash(anyList())).thenReturn("hash-2");
        when(vectorStoreModeResolver.resolve(anyInt())).thenReturn(AiVectorStoreMode.PGVECTOR);
        when(embeddingClient.embedAll(anyList())).thenReturn(List.of(new float[]{0.3f, 0.4f}));

        indexer.reindexBySourceRef("parent-faq", List.of("old-key-1"));

        verify(inMemoryVectorStore).removeByChunkKeys(List.of("old-key-1"));
        ArgumentCaptor<List<IndexedChunk>> captor = ArgumentCaptor.forClass(List.class);
        verify(embeddingRepository).saveEmbeddings(captor.capture(), eq("hash-2"), eq("text-embedding-3-small"));
        assertEquals(1, captor.getValue().size());
        assertEquals("import-parent-faq-001", captor.getValue().get(0).chunk().chunkId());
        verify(embeddingRepository).stampContentHash("hash-2", "text-embedding-3-small");
    }

    @Test
    void reindexChunkKey_clearsStoresWhenChunkMissing() {
        when(knowledgeChunkService.loadIndexableChunkByKey("gone")).thenReturn(Optional.empty());

        indexer.reindexChunkKey("gone");

        verify(embeddingRepository).clearEmbeddings(List.of("gone"));
        verify(inMemoryVectorStore).removeByChunkKeys(List.of("gone"));
        verify(embeddingClient, never()).embedAll(anyList());
    }

    private static KnowledgeChunk sampleChunk(String key) {
        return new KnowledgeChunk(
                key,
                "Parent FAQ",
                List.of("parent"),
                "Question?",
                "Answer.",
                "Q: Question?\nA: Answer.",
                false
        );
    }
}

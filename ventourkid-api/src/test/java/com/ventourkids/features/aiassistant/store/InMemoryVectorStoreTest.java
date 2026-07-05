package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryVectorStoreTest {

    @Test
    void search_returnsHighestSimilarityFirst() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsertAll(List.of(
                indexedChunk("about-001", "What is VentourKids?", new float[] {1.0f, 0.0f, 0.0f}),
                indexedChunk("guest-001", "Can I register?", new float[] {0.0f, 1.0f, 0.0f})
        ));

        List<ScoredChunk> results = store.search(new float[] {0.95f, 0.05f, 0.0f}, 2, 0.5d);

        assertEquals(1, results.size());
        assertEquals("about-001", results.get(0).chunk().chunkId());
        assertTrue(results.get(0).score() > 0.9d);
    }

    private static IndexedChunk indexedChunk(String id, String question, float[] embedding) {
        KnowledgeChunk chunk = new KnowledgeChunk(
                id,
                "Test",
                List.of("guest"),
                question,
                "Answer",
                "Q: " + question + "\nA: Answer",
                false
        );
        return new IndexedChunk(chunk, embedding);
    }
}

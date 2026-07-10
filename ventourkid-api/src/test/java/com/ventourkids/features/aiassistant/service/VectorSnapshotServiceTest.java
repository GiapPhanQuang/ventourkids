package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VectorSnapshotServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void saveAndLoad_roundTripPreservesEmbeddings() throws Exception {
        Path snapshotPath = tempDir.resolve("vectors.json");
        AiProperties properties = properties(snapshotPath.toString());
        VectorSnapshotService service = new VectorSnapshotService(properties, new ObjectMapper());

        KnowledgeChunk chunk = new KnowledgeChunk(
                "about-001",
                "About VentourKids",
                List.of("guest"),
                "What is VentourKids?",
                "A platform.",
                "context",
                false
        );
        List<KnowledgeChunk> chunks = List.of(chunk);
        String hash = service.computeContentHash(chunks);
        List<IndexedChunk> indexed = List.of(new IndexedChunk(chunk, new float[] {0.1f, 0.2f, 0.3f}));

        service.save(hash, "text-embedding-3-small", indexed);
        Optional<List<IndexedChunk>> loaded = service.loadIfValid(hash, "text-embedding-3-small");

        assertTrue(loaded.isPresent());
        assertEquals(1, loaded.get().size());
        assertEquals("about-001", loaded.get().get(0).chunk().chunkId());
        assertEquals(3, loaded.get().get(0).embedding().length);
    }

    @Test
    void loadIfValid_rejectsMismatchedHash() {
        Path snapshotPath = tempDir.resolve("vectors.json");
        AiProperties properties = properties(snapshotPath.toString());
        VectorSnapshotService service = new VectorSnapshotService(properties, new ObjectMapper());

        KnowledgeChunk chunk = new KnowledgeChunk(
                "about-001",
                "About VentourKids",
                List.of("guest"),
                "What is VentourKids?",
                "A platform.",
                "context",
                false
        );
        service.save(service.computeContentHash(chunks(chunk)), "text-embedding-3-small",
                List.of(new IndexedChunk(chunk, new float[] {1.0f})));

        Optional<List<IndexedChunk>> loaded = service.loadIfValid("different-hash", "text-embedding-3-small");
        assertTrue(loaded.isEmpty());
    }

    private static List<KnowledgeChunk> chunks(KnowledgeChunk chunk) {
        return List.of(chunk);
    }

    private static AiProperties properties(String filePath) {
        return new AiProperties(
                new AiProperties.KnowledgeBase("classpath:ai/test-knowledge-base.md", true, "./data/ai-knowledge"),
                new AiProperties.Retrieval(5, 0.38, 0.18, 0.12, 0.70, 500),
                new AiProperties.Cache(true, filePath),
                new AiProperties.RateLimit(30, 60)
        );
    }
}

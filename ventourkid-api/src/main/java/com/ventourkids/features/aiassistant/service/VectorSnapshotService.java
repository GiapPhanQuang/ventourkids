package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.store.VectorSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Persists and restores local vector snapshots to avoid re-embedding on every restart.
 */
@Service
public class VectorSnapshotService {
    private static final Logger log = LoggerFactory.getLogger(VectorSnapshotService.class);
    private static final int SNAPSHOT_VERSION = 1;

    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;

    public VectorSnapshotService(AiProperties aiProperties, ObjectMapper objectMapper) {
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
    }

    public String computeContentHash(List<KnowledgeChunk> chunks) {
        String payload = chunks.stream()
                .sorted(Comparator.comparing(KnowledgeChunk::chunkId))
                .map(KnowledgeChunk::content)
                .collect(Collectors.joining("\n---\n"));
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 not available", exception);
        }
    }

    public Optional<List<IndexedChunk>> loadIfValid(String contentHash, String embeddingModel) {
        if (!aiProperties.cache().enabled()) {
            return Optional.empty();
        }

        Path path = Path.of(aiProperties.cache().filePath());
        if (!Files.exists(path)) {
            return Optional.empty();
        }

        try {
            VectorSnapshot snapshot = objectMapper.readValue(path.toFile(), VectorSnapshot.class);
            if (snapshot.version() != SNAPSHOT_VERSION) {
                return Optional.empty();
            }
            if (!contentHash.equals(snapshot.contentHash()) || !embeddingModel.equals(snapshot.embeddingModel())) {
                return Optional.empty();
            }

            List<IndexedChunk> indexedChunks = snapshot.entries().stream()
                    .map(this::toIndexedChunk)
                    .toList();
            log.info("Loaded {} knowledge chunks from vector snapshot {}", indexedChunks.size(), path);
            return Optional.of(indexedChunks);
        } catch (IOException exception) {
            log.warn("Failed to read vector snapshot {}: {}", path, exception.getMessage());
            return Optional.empty();
        }
    }

    public void save(String contentHash, String embeddingModel, List<IndexedChunk> indexedChunks) {
        if (!aiProperties.cache().enabled()) {
            return;
        }

        Path path = Path.of(aiProperties.cache().filePath());
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }

            VectorSnapshot snapshot = new VectorSnapshot(
                    SNAPSHOT_VERSION,
                    contentHash,
                    embeddingModel,
                    indexedChunks.stream().map(this::toSnapshotEntry).toList()
            );
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), snapshot);
            log.info("Saved vector snapshot with {} chunks to {}", indexedChunks.size(), path);
        } catch (IOException exception) {
            log.warn("Failed to save vector snapshot {}: {}", path, exception.getMessage());
        }
    }

    private VectorSnapshot.VectorSnapshotEntry toSnapshotEntry(IndexedChunk indexedChunk) {
        KnowledgeChunk chunk = indexedChunk.chunk();
        List<Double> embedding = new java.util.ArrayList<>(indexedChunk.embedding().length);
        for (float value : indexedChunk.embedding()) {
            embedding.add((double) value);
        }
        return new VectorSnapshot.VectorSnapshotEntry(
                chunk.chunkId(),
                chunk.section(),
                chunk.audience(),
                chunk.question(),
                chunk.answer(),
                chunk.content(),
                chunk.placeholder(),
                embedding
        );
    }

    private IndexedChunk toIndexedChunk(VectorSnapshot.VectorSnapshotEntry entry) {
        float[] embedding = new float[entry.embedding().size()];
        for (int index = 0; index < entry.embedding().size(); index++) {
            embedding[index] = entry.embedding().get(index).floatValue();
        }
        KnowledgeChunk chunk = new KnowledgeChunk(
                entry.chunkId(),
                entry.section(),
                entry.audience(),
                entry.question(),
                entry.answer(),
                entry.content(),
                entry.placeholder()
        );
        return new IndexedChunk(chunk, embedding);
    }
}

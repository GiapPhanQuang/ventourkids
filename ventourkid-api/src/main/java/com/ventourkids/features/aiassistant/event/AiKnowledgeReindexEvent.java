package com.ventourkids.features.aiassistant.event;

import java.util.List;

/**
 * Fired after knowledge chunk mutations commit so indexing reads persisted rows.
 *
 * <p>Scopes:
 * <ul>
 *   <li>{@link Scope#FULL} — embed all approved chunks (startup / admin "Reindex all")</li>
 *   <li>{@link Scope#CHUNK_KEY} — embed or remove one chunk</li>
 *   <li>{@link Scope#SOURCE_REF} — embed chunks of one document/source; drop removed keys from memory store</li>
 * </ul>
 */
public record AiKnowledgeReindexEvent(
        Scope scope,
        String sourceRef,
        String chunkKey,
        List<String> removedChunkKeys,
        boolean force
) {
    public enum Scope {
        FULL,
        CHUNK_KEY,
        SOURCE_REF
    }

    public static AiKnowledgeReindexEvent full(boolean force) {
        return new AiKnowledgeReindexEvent(Scope.FULL, null, null, List.of(), force);
    }

    public static AiKnowledgeReindexEvent byChunkKey(String chunkKey) {
        return new AiKnowledgeReindexEvent(Scope.CHUNK_KEY, null, chunkKey, List.of(), true);
    }

    public static AiKnowledgeReindexEvent removeChunkKey(String chunkKey) {
        return new AiKnowledgeReindexEvent(Scope.CHUNK_KEY, null, chunkKey, List.of(chunkKey), true);
    }

    public static AiKnowledgeReindexEvent bySourceRef(String sourceRef, List<String> removedChunkKeys) {
        return new AiKnowledgeReindexEvent(
                Scope.SOURCE_REF,
                sourceRef,
                null,
                removedChunkKeys == null ? List.of() : List.copyOf(removedChunkKeys),
                true
        );
    }
}

package com.ventourkids.features.aiassistant.event;

/**
 * Fired after knowledge chunk mutations commit so indexing reads persisted rows.
 *
 * @param force when true, bypass vector snapshot / pgvector hash short-circuit (admin edit path).
 */
public record AiKnowledgeReindexEvent(boolean force) {
}

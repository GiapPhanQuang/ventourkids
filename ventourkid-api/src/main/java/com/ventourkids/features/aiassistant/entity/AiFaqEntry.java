package com.ventourkids.features.aiassistant.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * AI FAQ entry — table {@code ai_faq_entry} dropped. Content migrated to
 * {@link AiKnowledgeChunk} with {@code source_type=FAQ}. Stub retained for
 * compile and service compatibility; the JPA repository is a no-op at runtime.
 */
public class AiFaqEntry {

    private UUID id = UUID.randomUUID();
    private String question;
    private String answer;
    private boolean enabled = true;
    private int sortOrder;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}

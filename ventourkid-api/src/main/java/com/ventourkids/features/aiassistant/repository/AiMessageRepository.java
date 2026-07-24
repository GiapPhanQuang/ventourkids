package com.ventourkids.features.aiassistant.repository;

import com.ventourkids.features.aiassistant.entity.AiMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AiMessageRepository extends JpaRepository<AiMessage, UUID> {
    List<AiMessage> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);

    List<AiMessage> findTop20ByConversationIdOrderByCreatedAtDesc(UUID conversationId);
}

package com.ventourkids.features.aiassistant.repository;

import com.ventourkids.features.aiassistant.entity.AiConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AiConversationRepository extends JpaRepository<AiConversation, UUID> {
    Optional<AiConversation> findBySessionId(String sessionId);

    @Modifying
    @Query(value = """
            INSERT INTO ai_conversation (id, session_id, account_id, status, created_at, updated_at)
            VALUES (:id, :sessionId, :accountId, 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            ON CONFLICT (session_id) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(
            @Param("id") UUID id,
            @Param("sessionId") String sessionId,
            @Param("accountId") UUID accountId
    );
}

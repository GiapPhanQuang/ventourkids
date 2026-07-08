package com.ventourkids.features.aiassistant.repository;

import com.ventourkids.features.aiassistant.entity.AiKnowledgeDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AiKnowledgeDocumentRepository extends JpaRepository<AiKnowledgeDocument, UUID> {
    List<AiKnowledgeDocument> findAllByActiveTrueOrderByCreatedAtDesc();
}

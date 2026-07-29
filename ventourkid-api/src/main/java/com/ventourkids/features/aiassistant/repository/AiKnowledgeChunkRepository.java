package com.ventourkids.features.aiassistant.repository;

import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiKnowledgeChunkRepository extends JpaRepository<AiKnowledgeChunk, UUID> {
    List<AiKnowledgeChunk> findAllByOrderBySortOrderAscSectionAscQuestionAsc();

    List<AiKnowledgeChunk> findBySourceTypeOrderBySortOrderAscQuestionAsc(String sourceType);

    List<AiKnowledgeChunk> findAllByEnabledTrueOrderBySortOrderAscSectionAscQuestionAsc();

    Optional<AiKnowledgeChunk> findByChunkKey(String chunkKey);

    boolean existsByChunkKey(String chunkKey);

    List<AiKnowledgeChunk> findBySourceRef(String sourceRef);

    void deleteBySourceRef(String sourceRef);

    List<AiKnowledgeChunk> findByDocumentMetadataIsNotNullOrderByUpdatedAtDesc();

    List<AiKnowledgeChunk> findByDocumentMetadata_Id(UUID documentMetadataId);

    void deleteByDocumentMetadata_Id(UUID documentMetadataId);

    long count();
}

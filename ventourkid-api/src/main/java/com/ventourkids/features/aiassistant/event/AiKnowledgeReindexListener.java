package com.ventourkids.features.aiassistant.event;

import com.ventourkids.features.aiassistant.service.KnowledgeBaseIndexer;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

/**
 * Runs embedding work off the request thread so markdown import / chunk CRUD
 * can return as soon as Postgres commits.
 */
@Component
@RequiredArgsConstructor
public class AiKnowledgeReindexListener {
    private static final Logger log = LoggerFactory.getLogger(AiKnowledgeReindexListener.class);

    private final KnowledgeBaseIndexer knowledgeBaseIndexer;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReindexRequested(AiKnowledgeReindexEvent event) {
        try {
            switch (event.scope()) {
                case FULL -> knowledgeBaseIndexer.reindex(event.force());
                case CHUNK_KEY -> {
                    if (StringUtils.hasText(event.chunkKey())) {
                        knowledgeBaseIndexer.reindexChunkKey(event.chunkKey());
                    }
                }
                case SOURCE_REF -> {
                    if (StringUtils.hasText(event.sourceRef())) {
                        knowledgeBaseIndexer.reindexBySourceRef(event.sourceRef(), event.removedChunkKeys());
                    }
                }
                case DOCUMENT_METADATA -> {
                    if (event.documentMetadataId() != null) {
                        knowledgeBaseIndexer.reindexByDocumentMetadataId(
                                event.documentMetadataId(), event.removedChunkKeys());
                    }
                }
            }
        } catch (RuntimeException exception) {
            log.error("Async knowledge reindex failed for scope={}: {}",
                    event.scope(), exception.getMessage(), exception);
        }
    }
}

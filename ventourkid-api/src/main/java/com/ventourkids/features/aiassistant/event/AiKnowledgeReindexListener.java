package com.ventourkids.features.aiassistant.event;

import com.ventourkids.features.aiassistant.service.KnowledgeBaseIndexer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class AiKnowledgeReindexListener {
    private final KnowledgeBaseIndexer knowledgeBaseIndexer;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReindexRequested(AiKnowledgeReindexEvent event) {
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
        }
    }
}

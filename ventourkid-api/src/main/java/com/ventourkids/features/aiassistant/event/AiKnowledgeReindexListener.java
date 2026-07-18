package com.ventourkids.features.aiassistant.event;

import com.ventourkids.features.aiassistant.service.KnowledgeBaseIndexer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class AiKnowledgeReindexListener {
    private final KnowledgeBaseIndexer knowledgeBaseIndexer;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReindexRequested(AiKnowledgeReindexEvent event) {
        knowledgeBaseIndexer.reindex(event.force());
    }
}

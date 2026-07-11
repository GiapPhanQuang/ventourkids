package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class AiVectorStoreModeResolver {
    private static final Logger log = LoggerFactory.getLogger(AiVectorStoreModeResolver.class);

    private final AiProperties aiProperties;
    private final PgVectorAvailability pgVectorAvailability;

    public AiVectorStoreModeResolver(AiProperties aiProperties, PgVectorAvailability pgVectorAvailability) {
        this.aiProperties = aiProperties;
        this.pgVectorAvailability = pgVectorAvailability;
    }

    public AiVectorStoreMode resolve(int indexableChunkCount) {
        String configured = aiProperties.vectorStore().mode();
        if (configured == null || configured.isBlank()) {
            return AiVectorStoreMode.MEMORY;
        }

        String normalized = configured.trim().toLowerCase(Locale.ROOT);
        if ("auto".equals(normalized)) {
            if (!pgVectorAvailability.isAvailable()) {
                return AiVectorStoreMode.MEMORY;
            }
            int threshold = aiProperties.vectorStore().autoThreshold();
            return indexableChunkCount >= threshold ? AiVectorStoreMode.PGVECTOR : AiVectorStoreMode.MEMORY;
        }

        AiVectorStoreMode explicit = AiVectorStoreMode.parse(normalized);
        if (explicit == AiVectorStoreMode.PGVECTOR && !pgVectorAvailability.isAvailable()) {
            log.warn("ai.vector-store.mode=pgvector but pgvector is unavailable — falling back to in-memory store");
            return AiVectorStoreMode.MEMORY;
        }
        return explicit;
    }
}

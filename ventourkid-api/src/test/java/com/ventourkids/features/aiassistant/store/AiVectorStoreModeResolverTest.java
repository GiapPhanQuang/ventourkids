package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.config.AiPropertiesTestSupport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiVectorStoreModeResolverTest {

    private static AiProperties withVectorStore(String mode, int threshold, boolean fallback) {
        AiProperties base = AiPropertiesTestSupport.defaults();
        return new AiProperties(
                base.knowledgeBase(),
                base.retrieval(),
                base.cache(),
                base.rateLimit(),
                new AiProperties.VectorStore(mode, threshold, fallback)
        );
    }

    @Test
    void resolve_auto_usesMemoryBelowThreshold() {
        PgVectorAvailability availability = mock(PgVectorAvailability.class);
        when(availability.isAvailable()).thenReturn(true);

        AiVectorStoreModeResolver resolver = new AiVectorStoreModeResolver(
                withVectorStore("auto", 500, true), availability);

        assertEquals(AiVectorStoreMode.MEMORY, resolver.resolve(120));
    }

    @Test
    void resolve_auto_usesPgVectorAtThreshold() {
        PgVectorAvailability availability = mock(PgVectorAvailability.class);
        when(availability.isAvailable()).thenReturn(true);

        AiVectorStoreModeResolver resolver = new AiVectorStoreModeResolver(
                withVectorStore("auto", 500, true), availability);

        assertEquals(AiVectorStoreMode.PGVECTOR, resolver.resolve(500));
    }

    @Test
    void resolve_pgvector_fallsBackWhenUnavailable() {
        PgVectorAvailability availability = mock(PgVectorAvailability.class);
        when(availability.isAvailable()).thenReturn(false);

        AiVectorStoreModeResolver resolver = new AiVectorStoreModeResolver(
                withVectorStore("pgvector", 500, true), availability);

        assertEquals(AiVectorStoreMode.MEMORY, resolver.resolve(900));
    }
}

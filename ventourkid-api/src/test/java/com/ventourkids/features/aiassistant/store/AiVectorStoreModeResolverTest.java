package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.config.AiProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiVectorStoreModeResolverTest {

    @Test
    void resolve_auto_usesMemoryBelowThreshold() {
        AiProperties properties = mock(AiProperties.class);
        when(properties.vectorStore()).thenReturn(new AiProperties.VectorStore("auto", 500, true));
        PgVectorAvailability availability = mock(PgVectorAvailability.class);
        when(availability.isAvailable()).thenReturn(true);

        AiVectorStoreModeResolver resolver = new AiVectorStoreModeResolver(properties, availability);

        assertEquals(AiVectorStoreMode.MEMORY, resolver.resolve(120));
    }

    @Test
    void resolve_auto_usesPgVectorAtThreshold() {
        AiProperties properties = mock(AiProperties.class);
        when(properties.vectorStore()).thenReturn(new AiProperties.VectorStore("auto", 500, true));
        PgVectorAvailability availability = mock(PgVectorAvailability.class);
        when(availability.isAvailable()).thenReturn(true);

        AiVectorStoreModeResolver resolver = new AiVectorStoreModeResolver(properties, availability);

        assertEquals(AiVectorStoreMode.PGVECTOR, resolver.resolve(500));
    }

    @Test
    void resolve_pgvector_fallsBackWhenUnavailable() {
        AiProperties properties = mock(AiProperties.class);
        when(properties.vectorStore()).thenReturn(new AiProperties.VectorStore("pgvector", 500, true));
        PgVectorAvailability availability = mock(PgVectorAvailability.class);
        when(availability.isAvailable()).thenReturn(false);

        AiVectorStoreModeResolver resolver = new AiVectorStoreModeResolver(properties, availability);

        assertEquals(AiVectorStoreMode.MEMORY, resolver.resolve(900));
    }
}

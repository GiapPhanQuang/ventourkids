package com.ventourkids.features.aiassistant.store;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PgVectorCodecTest {

    @Test
    void toSqlLiteral_formatsVector() {
        assertEquals("[1.0,2.5,-3.0]", PgVectorCodec.toSqlLiteral(new float[] {1.0f, 2.5f, -3.0f}));
    }

    @Test
    void toSqlLiteral_rejectsEmptyEmbedding() {
        assertThrows(IllegalArgumentException.class, () -> PgVectorCodec.toSqlLiteral(new float[0]));
    }
}

package com.ventourkids.features.aiassistant.store;

/**
 * Converts float embeddings to pgvector SQL literals ({@code [1,2,3]}).
 */
public final class PgVectorCodec {
    private PgVectorCodec() {
    }

    public static String toSqlLiteral(float[] embedding) {
        if (embedding == null || embedding.length == 0) {
            throw new IllegalArgumentException("Embedding must not be empty");
        }
        StringBuilder builder = new StringBuilder(embedding.length * 8);
        builder.append('[');
        for (int index = 0; index < embedding.length; index++) {
            if (index > 0) {
                builder.append(',');
            }
            builder.append(embedding[index]);
        }
        builder.append(']');
        return builder.toString();
    }
}

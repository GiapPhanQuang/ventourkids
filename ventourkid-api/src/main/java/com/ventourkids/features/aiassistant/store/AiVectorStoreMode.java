package com.ventourkids.features.aiassistant.store;

import java.util.Locale;

public enum AiVectorStoreMode {
    MEMORY,
    PGVECTOR;

    public static AiVectorStoreMode parse(String value) {
        if (value == null || value.isBlank()) {
            return MEMORY;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "pgvector", "pg" -> PGVECTOR;
            case "memory", "in-memory", "inmemory" -> MEMORY;
            default -> MEMORY;
        };
    }
}

package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.features.aiassistant.service.KnowledgeChunkAudienceCodec;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class KnowledgeChunkEmbeddingRepository {
    private final JdbcTemplate jdbcTemplate;
    private final AiProperties aiProperties;
    private final KnowledgeChunkAudienceCodec audienceCodec;

    public KnowledgeChunkEmbeddingRepository(
            JdbcTemplate jdbcTemplate,
            AiProperties aiProperties,
            KnowledgeChunkAudienceCodec audienceCodec) {
        this.jdbcTemplate = jdbcTemplate;
        this.aiProperties = aiProperties;
        this.audienceCodec = audienceCodec;
    }

    public int countIndexableChunks() {
        if (aiProperties.knowledgeBase().excludePlaceholders()) {
            return queryCount("""
                    SELECT COUNT(*)::int
                    FROM ai_knowledge_chunk
                    WHERE enabled = TRUE AND placeholder = FALSE
                    """);
        }
        return queryCount("""
                SELECT COUNT(*)::int
                FROM ai_knowledge_chunk
                WHERE enabled = TRUE
                """);
    }

    public int countIndexedEmbeddings() {
        if (aiProperties.knowledgeBase().excludePlaceholders()) {
            return queryCount("""
                    SELECT COUNT(*)::int
                    FROM ai_knowledge_chunk
                    WHERE enabled = TRUE AND placeholder = FALSE AND embedding IS NOT NULL
                    """);
        }
        return queryCount("""
                SELECT COUNT(*)::int
                FROM ai_knowledge_chunk
                WHERE enabled = TRUE AND embedding IS NOT NULL
                """);
    }

    public boolean isIndexCurrent(String contentHash, String embeddingModel) {
        int expected = countIndexableChunks();
        if (expected == 0) {
            return false;
        }
        int indexed = countIndexedWithHash(contentHash, embeddingModel);
        return indexed == expected;
    }

    public void saveEmbeddings(List<IndexedChunk> chunks, String contentHash, String embeddingModel) {
        for (IndexedChunk indexedChunk : chunks) {
            KnowledgeChunk chunk = indexedChunk.chunk();
            String vectorLiteral = PgVectorCodec.toSqlLiteral(indexedChunk.embedding());
            jdbcTemplate.update("""
                    UPDATE ai_knowledge_chunk
                    SET embedding = ?::vector,
                        embedding_model = ?,
                        embedding_content_hash = ?,
                        updated_at = NOW()
                    WHERE chunk_key = ?
                    """,
                    vectorLiteral,
                    embeddingModel,
                    contentHash,
                    chunk.chunkId()
            );
        }
    }

    public void clearEmbeddings(List<String> chunkKeys) {
        if (chunkKeys == null || chunkKeys.isEmpty()) {
            return;
        }
        for (String chunkKey : chunkKeys) {
            jdbcTemplate.update("""
                    UPDATE ai_knowledge_chunk
                    SET embedding = NULL,
                        embedding_model = NULL,
                        embedding_content_hash = NULL,
                        updated_at = NOW()
                    WHERE chunk_key = ?
                    """,
                    chunkKey
            );
        }
    }

    /**
     * After a partial embed, stamp the global content hash on every indexed row so startup
     * {@code isIndexCurrent} remains valid without re-embedding untouched chunks.
     */
    public void stampContentHash(String contentHash, String embeddingModel) {
        jdbcTemplate.update("""
                UPDATE ai_knowledge_chunk
                SET embedding_content_hash = ?,
                    embedding_model = ?
                WHERE embedding IS NOT NULL
                """,
                contentHash,
                embeddingModel
        );
    }

    public List<ScoredChunk> search(float[] queryEmbedding, int topK, double minScore) {
        String vectorLiteral = PgVectorCodec.toSqlLiteral(queryEmbedding);
        String placeholderClause = aiProperties.knowledgeBase().excludePlaceholders()
                ? " AND placeholder = FALSE"
                : "";

        return jdbcTemplate.query(
                """
                SELECT chunk_key, section, audience, question, answer, placeholder,
                       (1 - (embedding <=> ?::vector)) AS score
                FROM ai_knowledge_chunk
                WHERE enabled = TRUE
                  AND embedding IS NOT NULL
                """
                        + placeholderClause
                        + """
                
                  AND (1 - (embedding <=> ?::vector)) >= ?
                ORDER BY embedding <=> ?::vector
                LIMIT ?
                """,
                (resultSet, rowNum) -> {
                    List<String> audience = audienceCodec.decode(resultSet.getString("audience"));
                    String section = resultSet.getString("section");
                    String question = resultSet.getString("question");
                    String answer = resultSet.getString("answer");
                    String content = "[Section: " + section + " | Audience: " + String.join(", ", audience) + "]\n"
                            + "Q: " + question + "\n"
                            + "A: " + answer;
                    KnowledgeChunk chunk = new KnowledgeChunk(
                            resultSet.getString("chunk_key"),
                            section,
                            audience,
                            question,
                            answer,
                            content,
                            resultSet.getBoolean("placeholder")
                    );
                    return new ScoredChunk(chunk, resultSet.getDouble("score"));
                },
                vectorLiteral,
                vectorLiteral,
                minScore,
                vectorLiteral,
                topK
        );
    }

    private int countIndexedWithHash(String contentHash, String embeddingModel) {
        if (aiProperties.knowledgeBase().excludePlaceholders()) {
            return queryCount("""
                    SELECT COUNT(*)::int
                    FROM ai_knowledge_chunk
                    WHERE enabled = TRUE
                      AND placeholder = FALSE
                      AND embedding IS NOT NULL
                      AND embedding_model = ?
                      AND embedding_content_hash = ?
                    """,
                    embeddingModel,
                    contentHash
            );
        }
        return queryCount("""
                SELECT COUNT(*)::int
                FROM ai_knowledge_chunk
                WHERE enabled = TRUE
                  AND embedding IS NOT NULL
                  AND embedding_model = ?
                  AND embedding_content_hash = ?
                """,
                embeddingModel,
                contentHash
        );
    }

    private int queryCount(String sql, Object... args) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return count != null ? count : 0;
    }
}

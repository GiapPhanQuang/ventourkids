package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiPropertiesTestSupport;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiFaqServiceTest {

    @Mock
    private AiKnowledgeChunkRepository chunkRepository;

    @Mock
    private AiFaqEmbeddingCache faqEmbeddingCache;

    @Mock
    private OpenAiEmbeddingClient embeddingClient;

    private AiFaqService faqService;

    @BeforeEach
    void setUp() {
        faqService = new AiFaqService(
                chunkRepository,
                faqEmbeddingCache,
                embeddingClient,
                AiPropertiesTestSupport.defaults());
    }

    @Test
    void findInstantAnswer_returnsExactMatchWithoutEmbedding() {
        AiKnowledgeChunk entry = enabledFaq("Khách có tạo yêu cầu đặt tour cho trường không?", "Không.");
        when(chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc("FAQ")).thenReturn(List.of(entry));

        Optional<String> answer = faqService.findInstantAnswer("khach co tao yeu cau dat tour cho truong khong?");

        assertEquals(Optional.of("Không."), answer);
        verify(embeddingClient, never()).embed(any());
        verify(faqEmbeddingCache, never()).findBestAnswer(any(), anyDouble());
    }

    @Test
    void findInstantAnswer_usesSemanticMatchWhenExactMatchMissing() {
        when(chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc("FAQ")).thenReturn(List.of());
        when(embeddingClient.embed("tôi có thể tạo yêu cầu đặt tour không?"))
                .thenReturn(new float[] {0.2f, 0.8f});
        when(faqEmbeddingCache.findBestAnswer(any(), anyDouble()))
                .thenReturn(Optional.of("Không. Chỉ đại diện nhà trường mới tạo yêu cầu."));

        Optional<String> answer = faqService.findInstantAnswer("tôi có thể tạo yêu cầu đặt tour không?");

        assertTrue(answer.isPresent());
        assertEquals("Không. Chỉ đại diện nhà trường mới tạo yêu cầu.", answer.get());
    }

    private static AiKnowledgeChunk enabledFaq(String question, String answer) {
        AiKnowledgeChunk chunk = new AiKnowledgeChunk();
        chunk.setSourceType("FAQ");
        chunk.setQuestion(question);
        chunk.setAnswer(answer);
        chunk.setEnabled(true);
        chunk.setSortOrder(0);
        return chunk;
    }
}

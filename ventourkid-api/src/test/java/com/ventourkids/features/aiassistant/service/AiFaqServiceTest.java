package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.entity.AiFaqEntry;
import com.ventourkids.features.aiassistant.repository.AiFaqEntryRepository;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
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
    private AiFaqEntryRepository faqEntryRepository;

    @Mock
    private AiFaqEmbeddingCache faqEmbeddingCache;

    @Mock
    private OpenAiEmbeddingClient embeddingClient;

    @Mock
    private AiProperties aiProperties;

    @InjectMocks
    private AiFaqService faqService;

    @Test
    void findInstantAnswer_returnsExactMatchWithoutEmbedding() {
        AiFaqEntry entry = enabledEntry("Khách có tạo yêu cầu đặt tour cho trường không?", "Không.");
        when(faqEntryRepository.findAllByOrderBySortOrderAscQuestionAsc()).thenReturn(List.of(entry));

        Optional<String> answer = faqService.findInstantAnswer("khach co tao yeu cau dat tour cho truong khong?");

        assertEquals(Optional.of("Không."), answer);
        verify(embeddingClient, never()).embed(any());
        verify(faqEmbeddingCache, never()).findBestAnswer(any(), anyDouble());
    }

    @Test
    void findInstantAnswer_usesSemanticMatchWhenExactMatchMissing() {
        when(faqEntryRepository.findAllByOrderBySortOrderAscQuestionAsc()).thenReturn(List.of());
        when(aiProperties.retrieval()).thenReturn(new AiProperties.Retrieval(5, 0.38, 0.18, 0.12, 0.70, 500));
        when(embeddingClient.embed("tôi có thể tạo yêu cầu đặt tour không?"))
                .thenReturn(new float[] {0.2f, 0.8f});
        when(faqEmbeddingCache.findBestAnswer(any(), anyDouble()))
                .thenReturn(Optional.of("Không. Chỉ đại diện nhà trường mới tạo yêu cầu."));

        Optional<String> answer = faqService.findInstantAnswer("tôi có thể tạo yêu cầu đặt tour không?");

        assertTrue(answer.isPresent());
        assertEquals("Không. Chỉ đại diện nhà trường mới tạo yêu cầu.", answer.get());
    }

    private static AiFaqEntry enabledEntry(String question, String answer) {
        AiFaqEntry entry = new AiFaqEntry();
        entry.setQuestion(question);
        entry.setAnswer(answer);
        entry.setEnabled(true);
        entry.setSortOrder(0);
        return entry;
    }
}

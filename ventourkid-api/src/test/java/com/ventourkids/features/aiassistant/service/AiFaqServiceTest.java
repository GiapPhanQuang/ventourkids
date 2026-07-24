package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.config.AiPropertiesTestSupport;
import com.ventourkids.features.aiassistant.dto.CreateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.event.AiKnowledgeReindexEvent;
import com.ventourkids.features.aiassistant.model.AiKnowledgeChunkSourceType;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.argThat;

@ExtendWith(MockitoExtension.class)
class AiFaqServiceTest {

    @Mock
    private AiKnowledgeChunkRepository chunkRepository;

    @Mock
    private AiFaqEmbeddingCache faqEmbeddingCache;

    @Mock
    private OpenAiEmbeddingClient embeddingClient;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private KnowledgeChunkAudienceCodec audienceCodec;
    private AiFaqService faqService;

    @BeforeEach
    void setUp() {
        audienceCodec = new KnowledgeChunkAudienceCodec(new ObjectMapper());
        faqService = new AiFaqService(
                chunkRepository,
                audienceCodec,
                faqEmbeddingCache,
                embeddingClient,
                AiPropertiesTestSupport.defaults(),
                eventPublisher
        );
    }

    @Test
    void create_persistsAudienceAsJsonArray() {
        when(chunkRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        faqService.create(new CreateAiFaqEntryRequest("Question?", "Answer.", true, 1));

        verify(chunkRepository).save(argThat(chunk ->
                audienceCodec.encode(KnowledgeChunkAudienceCodec.ALL_AUDIENCES).equals(chunk.getAudience())));
    }

    @Test
    void findInstantAnswer_returnsExactMatchWithoutEmbedding() {
        AiKnowledgeChunk entry = enabledFaq("Khách có tạo yêu cầu đặt tour cho trường không?", "Không.");
        when(chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc(AiKnowledgeChunkSourceType.FAQ))
                .thenReturn(List.of(entry));

        Optional<String> answer = faqService.findInstantAnswer("khach co tao yeu cau dat tour cho truong khong?");

        assertEquals(Optional.of("Không."), answer);
        verify(embeddingClient, never()).embed(any());
        verify(faqEmbeddingCache, never()).findBestAnswer(any(), anyDouble());
    }

    @Test
    void findInstantAnswer_usesSemanticMatchWhenExactMatchMissing() {
        when(chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc(AiKnowledgeChunkSourceType.FAQ))
                .thenReturn(List.of());
        when(embeddingClient.embed("tôi có thể tạo yêu cầu đặt tour không?"))
                .thenReturn(new float[] {0.2f, 0.8f});
        when(faqEmbeddingCache.findBestAnswer(any(), anyDouble()))
                .thenReturn(Optional.of("Không. Chỉ đại diện nhà trường mới tạo yêu cầu."));

        Optional<String> answer = faqService.findInstantAnswer("tôi có thể tạo yêu cầu đặt tour không?");

        assertTrue(answer.isPresent());
        assertEquals("Không. Chỉ đại diện nhà trường mới tạo yêu cầu.", answer.get());
    }

    @Test
    void create_persistsFaqKnowledgeChunk() {
        when(chunkRepository.save(any(AiKnowledgeChunk.class))).thenAnswer(invocation -> invocation.getArgument(0));

        faqService.create(new CreateAiFaqEntryRequest("Q?", "A.", true, 3));

        ArgumentCaptor<AiKnowledgeChunk> captor = ArgumentCaptor.forClass(AiKnowledgeChunk.class);
        verify(chunkRepository).save(captor.capture());
        AiKnowledgeChunk saved = captor.getValue();
        assertThat(saved.getSourceType()).isEqualTo(AiKnowledgeChunkSourceType.FAQ);
        assertThat(saved.getSection()).isEqualTo("FAQ");
        assertThat(saved.getChunkKey()).startsWith("faq-");
        assertThat(saved.getSourceRef()).isEqualTo(saved.getId().toString());
        assertThat(saved.getAudience()).isEqualTo(audienceCodec.encode(KnowledgeChunkAudienceCodec.ALL_AUDIENCES));
        assertThat(saved.getQuestion()).isEqualTo("Q?");
        assertThat(saved.getAnswer()).isEqualTo("A.");
        verify(chunkRepository).flush();
        verify(faqEmbeddingCache).invalidate();
        verify(eventPublisher).publishEvent(any(AiKnowledgeReindexEvent.class));
    }

    @Test
    void update_rejectsNonFaqChunk() {
        UUID id = UUID.randomUUID();
        AiKnowledgeChunk seedChunk = enabledFaq("Q", "A");
        seedChunk.setSourceType(AiKnowledgeChunkSourceType.SEED);
        when(chunkRepository.findById(id)).thenReturn(Optional.of(seedChunk));

        org.junit.jupiter.api.Assertions.assertThrows(
                com.ventourkids.common.exception.AppException.class,
                () -> faqService.update(id, new UpdateAiFaqEntryRequest("Q2", "A2", true, 1))
        );
    }

    private static AiKnowledgeChunk enabledFaq(String question, String answer) {
        AiKnowledgeChunk chunk = new AiKnowledgeChunk();
        chunk.setId(UUID.randomUUID());
        chunk.setSourceType(AiKnowledgeChunkSourceType.FAQ);
        chunk.setQuestion(question);
        chunk.setAnswer(answer);
        chunk.setEnabled(true);
        chunk.setSortOrder(0);
        return chunk;
    }
}

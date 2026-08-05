package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.store.VectorStore;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link RagRetrievalService} — guard KB chưa sẵn sàng / câu hỏi rỗng.
 */
@ExtendWith(MockitoExtension.class)
class RagRetrievalServiceTest {

    @Mock private VectorStore vectorStore;
    @Mock private OpenAiEmbeddingClient embeddingClient;
    @Mock private AiPolicyService aiPolicyService;
    @Mock private AiChatRoleService chatRoleService;

    private RagRetrievalService service;

    @BeforeEach
    void setUp() {
        // AiProperties là record (final) → không mock được; các nhánh test (notReady/blank) không dùng nó nên truyền null.
        service = new RagRetrievalService(vectorStore, embeddingClient, null, aiPolicyService, chatRoleService);
    }

    @Test
    void retrieveForGeneration_kbNotReady_throws() {
        when(vectorStore.isReady()).thenReturn(false);
        assertThat(assertThrows(AppException.class, () -> service.retrieveForGeneration("câu hỏi", null)).getCode())
                .isEqualTo("AI_KB_NOT_LOADED");
    }

    @Test
    void retrieveForGeneration_blankQuestion_returnsEmpty() {
        when(vectorStore.isReady()).thenReturn(true);

        var result = service.retrieveForGeneration("   ", null);

        assertThat(result.chunks()).isEmpty();
        assertThat(result.topScore()).isEqualTo(0d);
    }

    @Test
    void retrieve_blankQuestion_returnsEmptyList() {
        lenient().when(vectorStore.isReady()).thenReturn(true);
        assertThat(service.retrieve("")).isEmpty();
    }
}

package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.dto.AiConversationResponse;
import com.ventourkids.features.aiassistant.entity.AiConversation;
import com.ventourkids.features.aiassistant.entity.AiMessage;
import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.repository.AiConversationRepository;
import com.ventourkids.features.aiassistant.repository.AiMessageRepository;
import com.ventourkids.integration.openai.OpenAiChatModels;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link AiConversationService} — ACL phiên theo tài khoản, lịch sử hội thoại, lưu tin nhắn.
 */
@ExtendWith(MockitoExtension.class)
class AiConversationServiceTest {

    @Mock private AiConversationRepository conversationRepository;
    @Mock private AiMessageRepository messageRepository;

    private AiConversationService service;
    private final UUID conversationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AiConversationService(conversationRepository, messageRepository);
    }

    private AiQueryClientContext ctx(UUID accountId) {
        return new AiQueryClientContext("1.1.1.1", accountId, AiChatAudience.PARENT, "PARENT");
    }

    private AiMessage message(String role, String content) {
        AiMessage m = new AiMessage();
        m.setConversationId(conversationId);
        m.setRole(role);
        m.setContent(content);
        return m;
    }

    // ---------- validateSessionAccess ----------

    @Test
    void validateSessionAccess_accountSession_wrongOwner_forbidden() {
        UUID owner = UUID.randomUUID();
        assertThat(assertThrows(AppException.class,
                () -> service.validateSessionAccess("a-" + owner, ctx(UUID.randomUUID()))).getCode())
                .isEqualTo("FORBIDDEN");
    }

    @Test
    void validateSessionAccess_accountSession_correctOwner_ok() {
        UUID owner = UUID.randomUUID();
        assertThatCode(() -> service.validateSessionAccess("a-" + owner, ctx(owner))).doesNotThrowAnyException();
    }

    @Test
    void validateSessionAccess_nonAccountSession_ignored() {
        assertThatCode(() -> service.validateSessionAccess("public-guest-123", null)).doesNotThrowAnyException();
    }

    // ---------- getOrCreate ----------

    @Test
    void getOrCreate_existing_returnsResponse() {
        AiConversation conversation = mock(AiConversation.class);
        when(conversation.getId()).thenReturn(conversationId);
        when(conversation.getSessionId()).thenReturn("sess-1");
        when(conversationRepository.findBySessionId("sess-1")).thenReturn(Optional.of(conversation));

        AiConversationResponse response = service.getOrCreate("sess-1", null);

        assertThat(response.id()).isEqualTo(conversationId);
        assertThat(response.sessionId()).isEqualTo("sess-1");
    }

    @Test
    void getOrCreate_absent_insertsIdempotentThenReturns() {
        AiConversation created = mock(AiConversation.class);
        when(created.getId()).thenReturn(conversationId);
        when(created.getSessionId()).thenReturn("sess-2");
        when(conversationRepository.findBySessionId("sess-2"))
                .thenReturn(Optional.empty(), Optional.of(created));

        AiConversationResponse response = service.getOrCreate("sess-2", null);

        assertThat(response.id()).isEqualTo(conversationId);
        org.mockito.Mockito.verify(conversationRepository).insertIfAbsent(any(UUID.class), eq("sess-2"), any());
    }

    @Test
    void getBySessionId_notFound_throws() {
        when(conversationRepository.findBySessionId("missing")).thenReturn(Optional.empty());
        assertThat(assertThrows(AppException.class, () -> service.getBySessionId("missing", null)).getCode())
                .isEqualTo("AI_CONVERSATION_NOT_FOUND");
    }

    @Test
    void findConversationOrThrow_notFound_throws() {
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.empty());
        assertThat(assertThrows(AppException.class, () -> service.findConversationOrThrow(conversationId)).getCode())
                .isEqualTo("AI_CONVERSATION_NOT_FOUND");
    }

    // ---------- save messages ----------

    @Test
    void saveUserMessage_persistsUserRole() {
        when(messageRepository.save(any(AiMessage.class))).thenAnswer(i -> i.getArgument(0));

        AiMessage saved = service.saveUserMessage(conversationId, "xin chào");

        assertThat(saved.getRole()).isEqualTo("USER");
        assertThat(saved.getContent()).isEqualTo("xin chào");
    }

    @Test
    void saveAssistantMessage_persistsResponseTypeAndGrounded() {
        when(messageRepository.save(any(AiMessage.class))).thenAnswer(i -> i.getArgument(0));

        AiMessage saved = service.saveAssistantMessage(conversationId, "trả lời", AiChatResponseType.RAG, true);

        assertThat(saved.getRole()).isEqualTo("ASSISTANT");
        assertThat(saved.getResponseType()).isEqualTo("RAG");
        assertThat(saved.getGrounded()).isTrue();
    }

    // ---------- buildHistoryMessages ----------

    @Test
    void buildHistoryMessages_empty_returnsEmpty() {
        when(messageRepository.findTop20ByConversationIdOrderByCreatedAtDesc(conversationId)).thenReturn(List.of());
        assertThat(service.buildHistoryMessages(conversationId)).isEmpty();
    }

    @Test
    void buildHistoryMessages_mapsRolesChronologically() {
        // repo trả DESC (mới→cũ): [assistant, user] → sau reverse thành [user, assistant]
        when(messageRepository.findTop20ByConversationIdOrderByCreatedAtDesc(conversationId))
                .thenReturn(List.of(message("ASSISTANT", "chào bạn"), message("USER", "hello")));

        List<OpenAiChatModels.ChatMessage> history = service.buildHistoryMessages(conversationId);

        assertThat(history).hasSize(2);
        assertThat(history.get(0).role()).isEqualTo("user");
        assertThat(history.get(0).content()).isEqualTo("hello");
        assertThat(history.get(1).role()).isEqualTo("assistant");
    }
}

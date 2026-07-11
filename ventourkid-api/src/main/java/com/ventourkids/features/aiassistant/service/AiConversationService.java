package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.dto.AiConversationDetailResponse;
import com.ventourkids.features.aiassistant.dto.AiConversationResponse;
import com.ventourkids.features.aiassistant.dto.AiMessageResponse;
import com.ventourkids.features.aiassistant.entity.AiConversation;
import com.ventourkids.features.aiassistant.entity.AiMessage;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.repository.AiConversationRepository;
import com.ventourkids.features.aiassistant.repository.AiMessageRepository;
import com.ventourkids.integration.openai.OpenAiChatModels;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AiConversationService {
    private static final int HISTORY_LIMIT = 10;
    private static final Pattern ACCOUNT_SESSION_PATTERN = Pattern.compile(
            "^a-([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})(?:-x-[0-9a-f]{8})?$",
            Pattern.CASE_INSENSITIVE);

    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;

    @Transactional
    public AiConversationResponse getOrCreate(String sessionId, AiQueryClientContext context) {
        String normalizedSessionId = normalizeSessionId(sessionId);
        validateSessionAccess(normalizedSessionId, context);
        return conversationRepository.findBySessionId(normalizedSessionId)
                .map(this::toResponse)
                .orElseGet(() -> createConversationIdempotent(normalizedSessionId, context));
    }

    @Transactional(readOnly = true)
    public AiConversationDetailResponse getBySessionId(String sessionId, AiQueryClientContext context) {
        String normalizedSessionId = normalizeSessionId(sessionId);
        validateSessionAccess(normalizedSessionId, context);
        AiConversation conversation = conversationRepository.findBySessionId(normalizedSessionId)
                .orElseThrow(() -> new AppException("AI_CONVERSATION_NOT_FOUND", "Conversation not found",
                        HttpStatus.NOT_FOUND));
        List<AiMessageResponse> messages = messageRepository
                .findByConversationIdOrderByCreatedAtAsc(conversation.getId())
                .stream()
                .map(this::toMessageResponse)
                .toList();
        return new AiConversationDetailResponse(conversation.getId(), conversation.getSessionId(), messages);
    }

    @Transactional(readOnly = true)
    public AiConversation findConversationOrThrow(UUID conversationId) {
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new AppException("AI_CONVERSATION_NOT_FOUND", "Conversation not found",
                        HttpStatus.NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public AiConversation requireConversation(UUID conversationId, AiQueryClientContext context) {
        AiConversation conversation = findConversationOrThrow(conversationId);
        validateSessionAccess(conversation.getSessionId(), context);
        return conversation;
    }

    @Transactional
    public AiMessage saveUserMessage(UUID conversationId, String content) {
        return saveMessage(conversationId, "USER", content, null, null);
    }

    @Transactional
    public AiMessage saveAssistantMessage(
            UUID conversationId,
            String content,
            AiChatResponseType responseType,
            boolean grounded) {
        return saveMessage(
                conversationId,
                "ASSISTANT",
                content,
                responseType != null ? responseType.name() : null,
                grounded
        );
    }

    @Transactional(readOnly = true)
    public List<OpenAiChatModels.ChatMessage> buildHistoryMessages(UUID conversationId) {
        List<AiMessage> recent = messageRepository.findTop20ByConversationIdOrderByCreatedAtDesc(conversationId);
        if (recent.isEmpty()) {
            return List.of();
        }
        List<AiMessage> chronological = new ArrayList<>(recent);
        Collections.reverse(chronological);
        if (chronological.size() > HISTORY_LIMIT * 2) {
            chronological = chronological.subList(chronological.size() - HISTORY_LIMIT * 2, chronological.size());
        }
        return chronological.stream()
                .map(message -> new OpenAiChatModels.ChatMessage(
                        mapRole(message.getRole()),
                        message.getContent()
                ))
                .toList();
    }

    private AiConversationResponse createConversationIdempotent(String sessionId, AiQueryClientContext context) {
        UUID accountId = context != null ? context.accountId() : null;
        conversationRepository.insertIfAbsent(UUID.randomUUID(), sessionId, accountId);
        AiConversation conversation = conversationRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new AppException(
                        "AI_CONVERSATION_CREATE_FAILED",
                        "Conversation could not be created",
                        HttpStatus.INTERNAL_SERVER_ERROR
                ));
        return toResponse(conversation);
    }

    private AiMessage saveMessage(
            UUID conversationId,
            String role,
            String content,
            String responseType,
            Boolean grounded) {
        AiMessage message = new AiMessage();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content);
        message.setResponseType(responseType);
        message.setGrounded(grounded);
        return messageRepository.save(message);
    }

    private String normalizeSessionId(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return UUID.randomUUID().toString();
        }
        return sessionId.trim();
    }

    public void validateSessionAccess(String sessionId, AiQueryClientContext context) {
        Matcher matcher = ACCOUNT_SESSION_PATTERN.matcher(sessionId);
        if (!matcher.matches()) {
            return;
        }
        UUID ownerAccountId = UUID.fromString(matcher.group(1));
        if (context == null || context.accountId() == null || !context.accountId().equals(ownerAccountId)) {
            throw new AppException("FORBIDDEN", "You cannot access this conversation", HttpStatus.FORBIDDEN);
        }
    }

    private String mapRole(String role) {
        return "USER".equalsIgnoreCase(role) ? "user" : "assistant";
    }

    private AiConversationResponse toResponse(AiConversation conversation) {
        return new AiConversationResponse(conversation.getId(), conversation.getSessionId());
    }

    private AiMessageResponse toMessageResponse(AiMessage message) {
        return new AiMessageResponse(
                message.getId(),
                message.getRole(),
                message.getContent(),
                message.getResponseType(),
                message.getGrounded(),
                message.getCreatedAt()
        );
    }
}

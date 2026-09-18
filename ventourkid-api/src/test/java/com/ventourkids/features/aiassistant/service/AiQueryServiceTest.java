package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.config.AiPropertiesTestSupport;
import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.model.RagRetrievalResult;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.features.aiassistant.tool.AiDataToolResult;
import com.ventourkids.features.aiassistant.tool.AiDataToolRouter;
import com.ventourkids.integration.openai.OpenAiChatClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiQueryServiceTest {

    private static final AiQueryClientContext CONTEXT = AiQueryClientContext.anonymous("127.0.0.1");

    @Mock
    private RagRetrievalService ragRetrievalService;

    @Mock
    private OpenAiChatClient openAiChatClient;

    @Mock
    private AiPolicyService aiPolicyService;

    @Mock
    private AiChatbotConfigService chatbotConfigService;

    @Mock
    private AiFaqService faqService;

    @Mock
    private AiChatIntentService chatIntentService;

    @Mock
    private AiGuardrailService guardrailService;

    @Mock
    private AiChatQueryLogService queryLogService;

    @Mock
    private AiChatRoleService chatRoleService;

    @Mock
    private AiDataToolRouter dataToolRouter;

    private AiQueryService aiQueryService;

    @BeforeEach
    void setUp() {
        aiQueryService = new AiQueryService(
                ragRetrievalService,
                openAiChatClient,
                aiPolicyService,
                chatbotConfigService,
                faqService,
                chatIntentService,
                guardrailService,
                queryLogService,
                chatRoleService,
                AiPropertiesTestSupport.defaults(),
                dataToolRouter);
        lenient().when(dataToolRouter.route(anyString(), any())).thenReturn(Optional.empty());
    }

    @Test
    void answerQuestion_returnsWelcomeMessageForGreeting() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("xin chào")).thenReturn(false);
        when(chatIntentService.detect("xin chào")).thenReturn(Optional.of(AiChatIntentService.Intent.GREETING));
        when(chatbotConfigService.getWelcomeMessage(CONTEXT)).thenReturn("Xin chào! Tôi là trợ lý VentourKids.");

        AiQueryResponse response = aiQueryService.answerQuestion("xin chào", CONTEXT);

        assertEquals("Xin chào! Tôi là trợ lý VentourKids.", response.answer());
        assertTrue(response.grounded());
        verify(faqService, never()).findInstantAnswer(anyString());
        verify(ragRetrievalService, never()).retrieveForGeneration(anyString(), any());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
        verify(queryLogService).log(eq(CONTEXT), eq("xin chào"), any(), any(), anyLong(), isNull());
    }

    @Test
    void answerQuestion_returnsGuardrailMessageForBlockedQuestion() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("chẩn đoán bệnh cho học sinh")).thenReturn(true);

        AiQueryResponse response = aiQueryService.answerQuestion("chẩn đoán bệnh cho học sinh", CONTEXT);

        assertEquals(AiConstants.GUARDRAIL_MESSAGE, response.answer());
        verify(ragRetrievalService, never()).retrieveForGeneration(anyString(), any());
    }

    @Test
    void answerQuestion_returnsPoliteMessage() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked(anyString())).thenReturn(false);
        when(chatIntentService.detect("tôi có thể làm phiền bạn được không"))
                .thenReturn(Optional.of(AiChatIntentService.Intent.POLITE));

        AiQueryResponse response = aiQueryService.answerQuestion("tôi có thể làm phiền bạn được không", CONTEXT);

        assertEquals(AiConstants.POLITE_MESSAGE, response.answer());
        assertTrue(response.grounded());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
    }

    @Test
    void answerQuestion_returnsUngroundedFallbackWhenNoChunksRetrieved() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("unknown question")).thenReturn(false);
        when(chatIntentService.detect("unknown question")).thenReturn(Optional.empty());
        when(chatIntentService.isConversational("unknown question")).thenReturn(false);
        when(faqService.findInstantAnswer("unknown question")).thenReturn(Optional.empty());
        when(chatbotConfigService.getFallbackMessage()).thenReturn(AiConstants.FALLBACK_MESSAGE);
        when(ragRetrievalService.retrieveForGeneration(eq("unknown question"), any()))
                .thenReturn(new RagRetrievalResult(List.of(), 0d));

        AiQueryResponse response = aiQueryService.answerQuestion("unknown question", CONTEXT);

        assertTrue(response.answer().startsWith(AiConstants.FALLBACK_MESSAGE));
        assertTrue(response.answer().contains(AiConstants.UNGROUNDED_GUIDANCE));
        assertFalse(response.grounded());
        assertNull(response.sourceDisclaimer());
        assertTrue(response.sources().isEmpty());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
    }

    @Test
    void answerQuestion_returnsFallbackWhenKnowledgeBaseIsNotReady() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("booking flow")).thenReturn(false);
        when(chatIntentService.detect("booking flow")).thenReturn(Optional.empty());
        when(faqService.findInstantAnswer("booking flow")).thenReturn(Optional.empty());
        when(chatbotConfigService.getFallbackMessage()).thenReturn(AiConstants.FALLBACK_MESSAGE);
        when(ragRetrievalService.retrieveForGeneration(eq("booking flow"), any()))
                .thenThrow(new AppException("AI_KB_NOT_LOADED", "Knowledge base is not ready",
                        HttpStatus.SERVICE_UNAVAILABLE));

        AiQueryResponse response = aiQueryService.answerQuestion("booking flow", CONTEXT);

        assertTrue(response.answer().startsWith(AiConstants.FALLBACK_MESSAGE));
        assertFalse(response.grounded());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
    }

    @Test
    void answerQuestion_returnsFallbackWhenFaqEmbeddingIsUnavailable() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("policy question")).thenReturn(false);
        when(chatIntentService.detect("policy question")).thenReturn(Optional.empty());
        when(faqService.findInstantAnswer("policy question"))
                .thenThrow(new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI embedding request failed",
                        HttpStatus.SERVICE_UNAVAILABLE));
        when(chatbotConfigService.getFallbackMessage()).thenReturn(AiConstants.FALLBACK_MESSAGE);

        AiQueryResponse response = aiQueryService.answerQuestion("policy question", CONTEXT);

        assertTrue(response.answer().startsWith(AiConstants.FALLBACK_MESSAGE));
        assertFalse(response.grounded());
        verify(ragRetrievalService, never()).retrieveForGeneration(anyString(), any());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
    }

    @Test
    void answerQuestion_returnsGroundedResponseWithSources() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("What is VentourKids?")).thenReturn(false);
        when(chatIntentService.detect("What is VentourKids?")).thenReturn(Optional.empty());
        when(faqService.findInstantAnswer("What is VentourKids?")).thenReturn(Optional.empty());
        when(chatbotConfigService.getFallbackMessage()).thenReturn(AiConstants.FALLBACK_MESSAGE);
        when(chatbotConfigService.getSystemPrompt()).thenReturn(AiConstants.DEFAULT_SYSTEM_PROMPT);
        when(aiPolicyService.showSourceReference()).thenReturn(false);
        when(aiPolicyService.responseLanguage()).thenReturn("vi");
        when(aiPolicyService.roleBasedContextEnabled(any())).thenReturn(false);

        KnowledgeChunk chunk = new KnowledgeChunk(
                "about-001",
                "About VentourKids",
                List.of("guest"),
                "What is VentourKids?",
                "An experiential learning platform.",
                "context",
                false
        );
        when(ragRetrievalService.retrieveForGeneration(eq("What is VentourKids?"), any()))
                .thenReturn(new RagRetrievalResult(List.of(new ScoredChunk(chunk, 0.92d)), 0.92d));
        when(ragRetrievalService.buildContext(any())).thenReturn("context");
        when(openAiChatClient.generate(contains("Trợ lý AI VentourKids"), contains("What is VentourKids?")))
                .thenReturn("VentourKids is an experiential learning platform.");

        AiQueryResponse response = aiQueryService.answerQuestion("What is VentourKids?", CONTEXT);

        assertTrue(response.grounded());
        assertNull(response.sourceDisclaimer());
        assertTrue(response.sources().isEmpty());
    }

    @Test
    void answerQuestion_returnsFallbackWhenOpenAiChatIsUnavailable() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("What is VentourKids?")).thenReturn(false);
        when(chatIntentService.detect("What is VentourKids?")).thenReturn(Optional.empty());
        when(faqService.findInstantAnswer("What is VentourKids?")).thenReturn(Optional.empty());
        when(chatbotConfigService.getFallbackMessage()).thenReturn(AiConstants.FALLBACK_MESSAGE);
        when(chatbotConfigService.getSystemPrompt()).thenReturn(AiConstants.DEFAULT_SYSTEM_PROMPT);
        when(aiPolicyService.responseLanguage()).thenReturn("vi");
        when(aiPolicyService.roleBasedContextEnabled(any())).thenReturn(false);

        KnowledgeChunk chunk = new KnowledgeChunk(
                "about-001",
                "About VentourKids",
                List.of("guest"),
                "What is VentourKids?",
                "An experiential learning platform.",
                "context",
                false
        );
        when(ragRetrievalService.retrieveForGeneration(eq("What is VentourKids?"), any()))
                .thenReturn(new RagRetrievalResult(List.of(new ScoredChunk(chunk, 0.92d)), 0.92d));
        when(ragRetrievalService.buildContext(any())).thenReturn("context");
        when(openAiChatClient.generate(anyString(), anyString()))
                .thenThrow(new AppException("AI_SERVICE_UNAVAILABLE", "OpenAI API key is not configured",
                        HttpStatus.SERVICE_UNAVAILABLE));

        AiQueryResponse response = aiQueryService.answerQuestion("What is VentourKids?", CONTEXT);

        assertTrue(response.answer().startsWith(AiConstants.FALLBACK_MESSAGE));
        assertFalse(response.grounded());
    }

    @Test
    void answerQuestion_returnsInstantFaqAnswerWithoutCallingLlm() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("VentourKids là gì?")).thenReturn(false);
        when(chatIntentService.detect("VentourKids là gì?")).thenReturn(Optional.empty());
        when(faqService.findInstantAnswer("VentourKids là gì?"))
                .thenReturn(Optional.of("VentourKids là nền tảng học tập trải nghiệm."));

        AiQueryResponse response = aiQueryService.answerQuestion("VentourKids là gì?", CONTEXT);

        assertEquals("VentourKids là nền tảng học tập trải nghiệm.", response.answer());
        assertTrue(response.grounded());
        verify(ragRetrievalService, never()).retrieveForGeneration(anyString(), any());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
    }

    @Test
    void answerQuestion_returnsDisabledMessageWhenChatbotOff() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(false);

        AiQueryResponse response = aiQueryService.answerQuestion("VentourKids là gì?", CONTEXT);

        assertFalse(response.grounded());
        assertTrue(response.answer().startsWith(AiConstants.CHATBOT_DISABLED_MESSAGE));
        assertTrue(response.answer().contains(AiConstants.UNGROUNDED_GUIDANCE));
        verify(ragRetrievalService, never()).retrieveForGeneration(anyString(), any());
        verify(openAiChatClient, never()).generate(anyString(), anyString());
    }

    @Test
    void answerQuestion_usesDataToolBeforeRag() {
        when(aiPolicyService.isChatbotEnabled()).thenReturn(true);
        when(guardrailService.isBlocked("có bao nhiêu tour")).thenReturn(false);
        when(chatIntentService.detect("có bao nhiêu tour")).thenReturn(Optional.empty());
        when(dataToolRouter.route(eq("có bao nhiêu tour"), any())).thenReturn(Optional.of(
                new AiDataToolResult(
                        "PUBLIC_TOUR_COUNT",
                        Map.of("publishedPackageCount", 5L),
                        "publishedPackageCount=5"
                )
        ));
        when(chatbotConfigService.getFallbackMessage()).thenReturn(AiConstants.FALLBACK_MESSAGE);
        when(chatbotConfigService.getSystemPrompt()).thenReturn(AiConstants.DEFAULT_SYSTEM_PROMPT);
        when(aiPolicyService.responseLanguage()).thenReturn("vi");
        when(aiPolicyService.roleBasedContextEnabled(any())).thenReturn(false);
        when(openAiChatClient.generate(contains("data tool"), contains("publishedPackageCount=5")))
                .thenReturn("Hiện có 5 gói tour công khai trên VentourKids.");

        AiQueryResponse response = aiQueryService.answerQuestion("có bao nhiêu tour", CONTEXT);

        assertTrue(response.grounded());
        assertEquals("Hiện có 5 gói tour công khai trên VentourKids.", response.answer());
        verify(faqService, never()).findInstantAnswer(anyString());
        verify(ragRetrievalService, never()).retrieveForGeneration(anyString(), any());
    }
}

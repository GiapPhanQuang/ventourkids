package com.ventourkids.features.aiassistant.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatIntentServiceTest {

    private final AiChatIntentService chatIntentService = new AiChatIntentService();

    @Test
    void detect_recognizesGreetingThanksAndGoodbye() {
        assertEquals(AiChatIntentService.Intent.GREETING, chatIntentService.detect("xin chào").orElseThrow());
        assertEquals(AiChatIntentService.Intent.THANKS, chatIntentService.detect("cảm ơn bạn").orElseThrow());
        assertEquals(AiChatIntentService.Intent.GOODBYE, chatIntentService.detect("tạm biệt").orElseThrow());
    }

    @Test
    void detect_recognizesPolitePhrases() {
        assertEquals(
                AiChatIntentService.Intent.POLITE,
                chatIntentService.detect("tôi có thể làm phiền bạn được không").orElseThrow()
        );
        assertEquals(AiChatIntentService.Intent.POLITE, chatIntentService.detect("cho em hỏi chút").orElseThrow());
    }

    @Test
    void detect_rejectsRealQuestions() {
        assertFalse(chatIntentService.detect("VentourKids là gì?").isPresent());
        assertFalse(chatIntentService.detect("tôi có thể tạo yêu cầu đặt tour không?").isPresent());
        // "được không" alone must not steal account/FAQ questions
        assertFalse(chatIntentService.detect("tôi có thể đăng kí tài khoản được không").isPresent());
        assertFalse(chatIntentService.detect("tôi có thể đăng ký tài khoản được không?").isPresent());
        assertFalse(chatIntentService.detect("có đăng ký tài khoản được không?").isPresent());
    }
}

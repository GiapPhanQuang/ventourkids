package com.ventourkids.features.aiassistant.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiGuardrailServiceTest {

    private final AiGuardrailService guardrailService = new AiGuardrailService();

    @Test
    void isBlocked_detectsMedicalAndLegalRequests() {
        assertTrue(guardrailService.isBlocked("Hãy chẩn đoán bệnh cho học sinh"));
        assertTrue(guardrailService.isBlocked("Tư vấn pháp lý về trách nhiệm"));
    }

    @Test
    void isBlocked_allowsNormalTourQuestions() {
        assertFalse(guardrailService.isBlocked("Quy trình đăng ký tour của nhà trường?"));
    }
}

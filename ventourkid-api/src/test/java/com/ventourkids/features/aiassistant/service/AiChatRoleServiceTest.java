package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiChatRoleServiceTest {

    private final AiChatRoleService chatRoleService = new AiChatRoleService();

    @Test
    void resolveAudience_mapsParentAndSchoolRepresentative() {
        assertEquals(AiChatAudience.PARENT, chatRoleService.resolveAudience("PARENT", true));
        assertEquals(
                AiChatAudience.SCHOOL_REPRESENTATIVE,
                chatRoleService.resolveAudience("SCHOOL_REPRESENTATIVE", true)
        );
        assertEquals(AiChatAudience.GUEST, chatRoleService.resolveAudience("PARENT", false));
    }

    @Test
    void resolvePrimaryRoleCode_prefersParentOverStaff() {
        String role = chatRoleService.resolvePrimaryRoleCode(List.of(
                new SimpleGrantedAuthority("ROLE_TOUR_MANAGER"),
                new SimpleGrantedAuthority("ROLE_PARENT")
        ));
        assertEquals("PARENT", role);
    }

    @Test
    void isChunkAccessible_filtersByAudience() {
        assertTrue(chatRoleService.isChunkAccessible(List.of("guest"), AiChatAudience.GUEST, true));
        assertTrue(chatRoleService.isChunkAccessible(List.of("parent"), AiChatAudience.PARENT, true));
        assertTrue(chatRoleService.isChunkAccessible(List.of("guest"), AiChatAudience.PARENT, true));
        assertFalse(chatRoleService.isChunkAccessible(List.of("parent"), AiChatAudience.GUEST, true));
        assertFalse(chatRoleService.isChunkAccessible(List.of("school_representative"), AiChatAudience.PARENT, true));
    }

    @Test
    void suggestedQuestions_returnsRoleSpecificListWhenEnabled() {
        List<String> parentQuestions = chatRoleService.suggestedQuestions(
                AiChatAudience.PARENT,
                List.of("Admin default"),
                true
        );
        assertTrue(parentQuestions.get(0).contains("liên kết"));
    }

    @Test
    void rewriteForRoleRetrieval_mapsCapabilityQuestionByAudience() {
        assertEquals(
                "Phụ huynh dùng VentourKids để làm gì?",
                chatRoleService.rewriteForRoleRetrieval(
                        "tôi có thể làm gì",
                        AiChatAudience.PARENT,
                        true
                ).orElseThrow()
        );
        assertEquals(
                "Đại diện nhà trường làm gì trên VentourKids?",
                chatRoleService.rewriteForRoleRetrieval(
                        "tôi có thể làm gì",
                        AiChatAudience.SCHOOL_REPRESENTATIVE,
                        true
                ).orElseThrow()
        );
    }

    @Test
    void directCapabilityAnswer_returnsSchoolRepresentativeText() {
        String answer = chatRoleService.directCapabilityAnswer(AiChatAudience.SCHOOL_REPRESENTATIVE).orElseThrow();
        assertTrue(answer.contains("yêu cầu tour"));
        assertFalse(answer.toLowerCase(Locale.ROOT).contains("liên kết với con"));
    }

    @Test
    void rewriteForRoleRetrieval_skipsWhenDisabled() {
        assertTrue(chatRoleService.rewriteForRoleRetrieval(
                "tôi có thể làm gì",
                AiChatAudience.PARENT,
                false
        ).isEmpty());
    }
}

package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.entity.AiConversation;
import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiClientContextResolverTest {

    @Mock
    private AiChatRoleService chatRoleService;

    @Mock
    private AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    @InjectMocks
    private AiClientContextResolver resolver;

    @Test
    void enrichFromConversation_resolvesSchoolRepresentativeFromSessionId() {
        UUID accountId = UUID.fromString("11111111-1111-4111-8111-111111111111");
        AiConversation conversation = new AiConversation();
        conversation.setSessionId("a-" + accountId + "-x-deadbeef");
        conversation.setAccountId(accountId);

        when(accountRoleAssignmentRepository.findRoleCodesByAccountId(accountId))
                .thenReturn(List.of("SCHOOL_REPRESENTATIVE"));
        when(chatRoleService.resolvePrimaryRoleCode(org.mockito.ArgumentMatchers.any()))
                .thenReturn("SCHOOL_REPRESENTATIVE");
        when(chatRoleService.resolveAudience("SCHOOL_REPRESENTATIVE", true))
                .thenReturn(AiChatAudience.SCHOOL_REPRESENTATIVE);

        AiQueryClientContext enriched = resolver.enrichFromConversation(
                AiQueryClientContext.anonymous("127.0.0.1"),
                conversation
        );

        assertEquals(accountId, enriched.accountId());
        assertEquals(AiChatAudience.SCHOOL_REPRESENTATIVE, enriched.audience());
        assertEquals("SCHOOL_REPRESENTATIVE", enriched.roleCode());
    }
}

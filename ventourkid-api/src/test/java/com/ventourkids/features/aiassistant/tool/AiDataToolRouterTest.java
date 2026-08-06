package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.service.AiPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiDataToolRouterTest {

    @Mock
    private AiPolicyService aiPolicyService;

    @Test
    void route_returnsEmptyWhenPolicyDisabled() {
        when(aiPolicyService.dataToolsEnabled()).thenReturn(false);
        AiDataToolRouter router = new AiDataToolRouter(aiPolicyService, new AiDataToolRegistry(List.of(stubTool())));

        assertTrue(router.route("có bao nhiêu tour", AiQueryClientContext.anonymous("1")).isEmpty());
    }

    @Test
    void route_executesFirstMatchingTool() {
        when(aiPolicyService.dataToolsEnabled()).thenReturn(true);
        AiDataToolRouter router = new AiDataToolRouter(aiPolicyService, new AiDataToolRegistry(List.of(stubTool())));

        Optional<AiDataToolResult> result = router.route("mấy gói tour", AiQueryClientContext.anonymous("1"));

        assertTrue(result.isPresent());
        assertEquals("TEST_TOOL", result.get().toolCode());
        assertEquals(3, result.get().facts().get("publishedPackageCount"));
    }

    @Test
    void route_skipsToolWhenAudienceNotAllowed() {
        when(aiPolicyService.dataToolsEnabled()).thenReturn(true);
        AiDataTool schoolOnly = schoolStubTool();
        AiDataToolRouter router = new AiDataToolRouter(aiPolicyService, new AiDataToolRegistry(List.of(schoolOnly)));

        AiQueryClientContext guest = AiQueryClientContext.anonymous("1");
        assertTrue(router.route("bao nhieu yeu cau tour", guest).isEmpty());

        AiQueryClientContext schoolRep = new AiQueryClientContext(
                "1",
                UUID.randomUUID(),
                AiChatAudience.SCHOOL_REPRESENTATIVE,
                "SCHOOL_REPRESENTATIVE"
        );
        Optional<AiDataToolResult> result = router.route("bao nhieu yeu cau tour", schoolRep);
        assertTrue(result.isPresent());
        assertEquals("SCHOOL_STUB", result.get().toolCode());
    }

    private static AiDataTool stubTool() {
        return new AiDataTool() {
            @Override
            public String code() {
                return "TEST_TOOL";
            }

            @Override
            public Set<AiChatAudience> supportedAudiences() {
                return EnumSet.allOf(AiChatAudience.class);
            }

            @Override
            public boolean matches(String question) {
                return question.contains("tour");
            }

            @Override
            public AiDataToolResult execute(String question, AiQueryClientContext context) {
                return new AiDataToolResult(code(), Map.of("publishedPackageCount", 3), "publishedPackageCount=3");
            }
        };
    }

    private static AiDataTool schoolStubTool() {
        return new AiDataTool() {
            @Override
            public String code() {
                return "SCHOOL_STUB";
            }

            @Override
            public Set<AiChatAudience> supportedAudiences() {
                return EnumSet.of(AiChatAudience.SCHOOL_REPRESENTATIVE);
            }

            @Override
            public boolean matches(String question) {
                return question.contains("yeu cau") || question.contains("yêu cầu");
            }

            @Override
            public AiDataToolResult execute(String question, AiQueryClientContext context) {
                return new AiDataToolResult(code(), Map.of("totalRequestCount", 2L), "totalRequestCount=2");
            }
        };
    }
}

package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.service.AiPolicyService;
import com.ventourkids.features.booking.service.SchoolTourRequestSummaryService;
import com.ventourkids.features.roster.service.ParentAssignedTourQueryService;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Phase 4 E2E guardrails: role-scoped tools must not cross audience boundaries.
 */
@ExtendWith(MockitoExtension.class)
class AiDataToolRoleIsolationTest {

    @Mock
    private AiPolicyService aiPolicyService;
    @Mock
    private PublicTourPackageService publicTourPackageService;
    @Mock
    private SchoolTourRequestSummaryService schoolTourRequestSummaryService;
    @Mock
    private ParentAssignedTourQueryService parentAssignedTourQueryService;

    private AiDataToolRouter router;

    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(aiPolicyService.dataToolsEnabled()).thenReturn(true);
        lenient().when(publicTourPackageService.countPublished()).thenReturn(7L);
        lenient().when(publicTourPackageService.searchPublic(null, null, null, null, null, null, "da lat")).thenReturn(List.of(
                new PublicTourPackageResponse(
                        UUID.randomUUID(),
                        "Tour Đà Lạt",
                        "Lớp 5",
                        "demo",
                        2,
                        30,
                        40,
                        null,
                        List.of(),
                        List.of("Đà Lạt"),
                        List.of(),
                        List.of()
                )
        ));
        lenient().when(schoolTourRequestSummaryService.summarizeForAccount(accountId)).thenReturn(Optional.of(
                new SchoolTourRequestSummaryService.SchoolTourRequestSummary("THCS A", 2L, Map.of("PENDING", 2L))
        ));
        lenient().when(parentAssignedTourQueryService.listForAccount(accountId)).thenReturn(Optional.of(
                new ParentAssignedTourQueryService.ParentAssignedTourSummary(1, List.of("Be An"), List.of())
        ));

        AiDataToolRegistry registry = new AiDataToolRegistry(List.of(
                new SchoolTourRequestSummaryDataTool(schoolTourRequestSummaryService),
                new ParentAssignedToursDataTool(parentAssignedTourQueryService),
                new PublicTourDetailDataTool(publicTourPackageService),
                new PublicTourSearchDataTool(publicTourPackageService),
                new PublicTourCountDataTool(publicTourPackageService)
        ));
        router = new AiDataToolRouter(aiPolicyService, registry);
    }

    @Test
    void guest_publicTourCount_only() {
        Optional<AiDataToolResult> result = router.route(
                "có bao nhiêu tour",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertTrue(result.isPresent());
        assertEquals(PublicTourCountDataTool.CODE, result.get().toolCode());
        assertEquals(7L, result.get().facts().get("publishedPackageCount"));
    }

    @Test
    void guest_cannotAccessParentOrSchoolTools() {
        assertTrue(router.route("tour nào được gán cho con tôi", guest()).isEmpty());
        assertTrue(router.route("bao nhiêu yêu cầu tour của trường tôi", guest()).isEmpty());
    }

    @Test
    void schoolRep_getsBookingSummary_notPublicCountForScopedQuestion() {
        Optional<AiDataToolResult> result = router.route(
                "bao nhiêu yêu cầu tour của trường tôi",
                schoolRep()
        );

        assertTrue(result.isPresent());
        assertEquals(SchoolTourRequestSummaryDataTool.CODE, result.get().toolCode());
        assertEquals(2L, result.get().facts().get("totalRequestCount"));
    }

    @Test
    void schoolRep_genericTourCount_stillPublicCatalog() {
        Optional<AiDataToolResult> result = router.route("có bao nhiêu tour", schoolRep());

        assertTrue(result.isPresent());
        assertEquals(PublicTourCountDataTool.CODE, result.get().toolCode());
    }

    @Test
    void parent_getsAssignedTours_notPublicCount() {
        Optional<AiDataToolResult> result = router.route("tour nào được gán cho con tôi", parent());

        assertTrue(result.isPresent());
        assertEquals(ParentAssignedToursDataTool.CODE, result.get().toolCode());
    }

    @Test
    void publicTool_doesNotMatchScopedParentPhrasing() {
        assertTrue(router.route("có bao nhiêu tour của con tôi", guest()).isEmpty());
    }

    @Test
    void guest_searchQuestion_prefersSearchTool() {
        Optional<AiDataToolResult> result = router.route("tour đi Đà Lạt có gì", guest());
        assertTrue(result.isPresent());
        assertEquals(PublicTourDetailDataTool.CODE, result.get().toolCode());
    }

    @Test
    void guest_broadTourQuestion_stillUsesSearchTool() {
        Optional<AiDataToolResult> result = router.route("bên mình đang có tour nào vậy", guest());
        assertTrue(result.isPresent());
        assertEquals(PublicTourSearchDataTool.CODE, result.get().toolCode());
    }

    private AiQueryClientContext guest() {
        return AiQueryClientContext.anonymous("127.0.0.1");
    }

    private AiQueryClientContext schoolRep() {
        return new AiQueryClientContext("127.0.0.1", accountId, AiChatAudience.SCHOOL_REPRESENTATIVE, "SCHOOL_REPRESENTATIVE");
    }

    private AiQueryClientContext parent() {
        return new AiQueryClientContext("127.0.0.1", accountId, AiChatAudience.PARENT, "PARENT");
    }
}

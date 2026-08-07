package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.roster.service.ParentAssignedTourQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentAssignedToursDataToolTest {

    @Mock
    private ParentAssignedTourQueryService assignedTourQueryService;

    @InjectMocks
    private ParentAssignedToursDataTool tool;

    private final UUID accountId = UUID.randomUUID();

    @Test
    void matches_parentTourQuestions() {
        assertTrue(tool.matches("tour nào được gán cho con tôi"));
        assertTrue(tool.matches("con tôi đi tour nào"));
        assertTrue(tool.matches("Tour của con tôi là gì?"));
        assertTrue(tool.matches("Con tôi đang đi tour nào?"));
        assertFalse(tool.matches("có bao nhiêu tour"));
    }

    @Test
    void execute_returnsAssignedTours() {
        when(assignedTourQueryService.listForAccount(accountId)).thenReturn(Optional.of(
                new ParentAssignedTourQueryService.ParentAssignedTourSummary(
                        1,
                        List.of("Bé An"),
                        List.of(new ParentAssignedTourQueryService.AssignedTourFact(
                                "Bé An",
                                "Tour Đà Lạt",
                                "SCHEDULED",
                                LocalDate.of(2026, 8, 1),
                                UUID.randomUUID(),
                                "PUBLISHED"
                        ))
                )
        ));

        AiQueryClientContext context = new AiQueryClientContext(
                "127.0.0.1",
                accountId,
                AiChatAudience.PARENT,
                "PARENT"
        );
        AiDataToolResult result = tool.execute("tour nào được gán cho con tôi", context);

        assertEquals(ParentAssignedToursDataTool.CODE, result.toolCode());
        assertEquals(1, result.facts().get("linkedChildCount"));
        assertEquals(1, result.facts().get("assignedTourCount"));
        verify(assignedTourQueryService).listForAccount(accountId);
    }
}

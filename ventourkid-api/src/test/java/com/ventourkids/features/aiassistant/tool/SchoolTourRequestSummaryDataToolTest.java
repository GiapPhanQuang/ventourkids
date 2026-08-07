package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.booking.service.SchoolTourRequestSummaryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SchoolTourRequestSummaryDataToolTest {

    @Mock
    private SchoolTourRequestSummaryService summaryService;

    @InjectMocks
    private SchoolTourRequestSummaryDataTool tool;

    private final UUID accountId = UUID.randomUUID();

    @Test
    void matches_schoolTourRequestQuestions() {
        assertTrue(tool.matches("bao nhiêu yêu cầu tour của trường tôi"));
        assertTrue(tool.matches("trạng thái booking của tôi"));
        assertTrue(tool.matches("Trạng thái yêu cầu đặt tour của trường tôi?"));
        assertTrue(tool.matches("Tiến độ booking hiện tại thế nào?"));
        assertFalse(tool.matches("có bao nhiêu tour công khai"));
    }

    @Test
    void execute_returnsScopedSummary() {
        when(summaryService.summarizeForAccount(accountId)).thenReturn(Optional.of(
                new SchoolTourRequestSummaryService.SchoolTourRequestSummary(
                        "THCS ABC",
                        3L,
                        Map.of("PENDING", 1L, "CONFIRMED", 2L)
                )
        ));

        AiQueryClientContext context = new AiQueryClientContext(
                "127.0.0.1",
                accountId,
                AiChatAudience.SCHOOL_REPRESENTATIVE,
                "SCHOOL_REPRESENTATIVE"
        );
        AiDataToolResult result = tool.execute("bao nhiêu yêu cầu tour của trường tôi", context);

        assertEquals(SchoolTourRequestSummaryDataTool.CODE, result.toolCode());
        assertEquals("THCS ABC", result.facts().get("schoolName"));
        assertEquals(3L, result.facts().get("totalRequestCount"));
        verify(summaryService).summarizeForAccount(accountId);
    }
}

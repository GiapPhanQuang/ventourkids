package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.booking.service.SchoolTourRequestDetailService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SchoolTourRequestDetailDataToolTest {
    @Mock
    private SchoolTourRequestDetailService detailService;

    @InjectMocks
    private SchoolTourRequestDetailDataTool tool;

    @Test
    void matches_detailQuestions_only() {
        assertTrue(tool.matches("xem chi tiết yêu cầu tour của trường tôi"));
        assertTrue(tool.matches("booking 123e4567-e89b-12d3-a456-426614174000 chi tiết"));
        assertFalse(tool.matches("bao nhiêu yêu cầu tour của trường tôi"));
    }

    @Test
    void execute_returnsScopedDetails() {
        UUID accountId = UUID.randomUUID();
        when(detailService.findDetailsForAccount(eq(accountId), any(), anyInt()))
                .thenReturn(Optional.of(
                        new SchoolTourRequestDetailService.SchoolTourRequestDetail(
                                "THCS ABC",
                                2,
                                List.of(new SchoolTourRequestDetailService.SchoolTourRequestFact(
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        "PENDING",
                                        "Tour Đà Lạt",
                                        LocalDate.of(2026, 9, 10),
                                        35,
                                        "Lớp 5",
                                        "2026-08-04T08:00:00Z"
                                ))
                        )
                ));

        AiDataToolResult result = tool.execute(
                "xem chi tiết yêu cầu tour của trường tôi",
                new AiQueryClientContext("127.0.0.1", accountId, AiChatAudience.SCHOOL_REPRESENTATIVE, "SCHOOL_REPRESENTATIVE")
        );

        assertEquals(SchoolTourRequestDetailDataTool.CODE, result.toolCode());
        assertEquals(true, result.facts().get("authorized"));
        assertEquals("THCS ABC", result.facts().get("schoolName"));
        verify(detailService).findDetailsForAccount(eq(accountId), any(), eq(5));
    }
}

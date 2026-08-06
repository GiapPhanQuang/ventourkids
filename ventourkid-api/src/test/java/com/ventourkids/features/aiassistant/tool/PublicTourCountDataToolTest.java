package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicTourCountDataToolTest {

    @Mock
    private PublicTourPackageService publicTourPackageService;

    @InjectMocks
    private PublicTourCountDataTool tool;

    @Test
    void matches_vietnameseTourCountQuestions() {
        assertTrue(tool.matches("có bao nhiêu tour"));
        assertTrue(tool.matches("hiện tại có bao nhiêu tour"));
        assertTrue(tool.matches("bao nhiêu chuyến tham quan"));
        assertTrue(tool.matches("mấy gói tour"));
        assertTrue(tool.matches("bao nhiêu gói tour công khai"));
        assertFalse(tool.matches("VentourKids là gì?"));
        assertFalse(tool.matches("bao nhiêu yêu cầu tour của trường tôi"));
        assertFalse(tool.matches("tour nào được gán cho con tôi"));
    }

    @Test
    void execute_returnsPublishedCount() {
        when(publicTourPackageService.countPublished()).thenReturn(12L);
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        AiDataToolResult result = tool.execute("có bao nhiêu tour", AiQueryClientContext.anonymous("127.0.0.1"));

        assertEquals(PublicTourCountDataTool.CODE, result.toolCode());
        assertEquals(12L, result.facts().get("publishedPackageCount"));
        verify(publicTourPackageService).countPublished();
        verify(publicTourPackageService).searchPublic(any(), any(), any(), any(), any(), any(), any());
    }
}

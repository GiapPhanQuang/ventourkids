package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.dto.AiSuggestedTour;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiTourSuggestionMapperTest {

    @Test
    void from_publicSearch_buildsPackageLinks() {
        AiDataToolResult result = new AiDataToolResult(
                PublicTourSearchDataTool.CODE,
                Map.of(
                        "tours",
                        List.of(
                                Map.of(
                                        "publicTourId", "11111111-1111-1111-1111-111111111111",
                                        "tourName", "Tour Đà Lạt",
                                        "priceFrom", "2500000",
                                        "destination", "Đà Lạt"
                                )
                        )
                ),
                "summary",
                "formatted"
        );

        List<AiSuggestedTour> suggestions = AiTourSuggestionMapper.from(result);

        assertEquals(1, suggestions.size());
        assertEquals("Tour Đà Lạt", suggestions.get(0).name());
        assertEquals("/tour-packages/11111111-1111-1111-1111-111111111111", suggestions.get(0).path());
    }

    @Test
    void from_publicDetail_buildsSingleLink() {
        AiDataToolResult result = new AiDataToolResult(
                PublicTourDetailDataTool.CODE,
                Map.of(
                        "found", true,
                        "publicTourId", "22222222-2222-2222-2222-222222222222",
                        "tourName", "Tour STEM",
                        "priceFrom", "300000"
                ),
                "summary",
                "formatted"
        );

        List<AiSuggestedTour> suggestions = AiTourSuggestionMapper.from(result);

        assertEquals(1, suggestions.size());
        assertTrue(suggestions.get(0).path().startsWith("/tour-packages/"));
    }

    @Test
    void from_schoolRequests_prefersPackageLink() {
        AiDataToolResult result = new AiDataToolResult(
                SchoolTourRequestDetailDataTool.CODE,
                Map.of(
                        "requests",
                        List.of(
                                Map.of(
                                        "bookingId", "33333333-3333-3333-3333-333333333333",
                                        "tourPackageId", "44444444-4444-4444-4444-444444444444",
                                        "tourName", "Tour Trường"
                                )
                        )
                ),
                "summary"
        );

        List<AiSuggestedTour> suggestions = AiTourSuggestionMapper.from(result);

        assertEquals(1, suggestions.size());
        assertEquals("/tour-packages/44444444-4444-4444-4444-444444444444", suggestions.get(0).path());
    }

    @Test
    void from_publicDetail_capacityAnswer_stillSuggestsTour() {
        AiDataToolResult result = new AiDataToolResult(
                PublicTourDetailDataTool.CODE,
                Map.of(
                        "found", true,
                        "publicTourId", "55555555-5555-5555-5555-555555555555",
                        "tourName", "Tham quan các cơ sở FPT",
                        "answerFocus", "CAPACITY_MAX",
                        "maxCapacity", 200,
                        "minCapacity", 30,
                        "priceFrom", "100000"
                ),
                "summary",
                "Tour này nhận tối đa **200 học sinh**."
        );

        List<AiSuggestedTour> suggestions = AiTourSuggestionMapper.from(result);

        assertEquals(1, suggestions.size());
        assertEquals("Tham quan các cơ sở FPT", suggestions.get(0).name());
        assertEquals("/tour-packages/55555555-5555-5555-5555-555555555555", suggestions.get(0).path());
    }
}

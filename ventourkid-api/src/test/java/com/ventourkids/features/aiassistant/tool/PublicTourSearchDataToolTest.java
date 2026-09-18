package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicTourSearchDataToolTest {

    @Mock
    private PublicTourPackageService publicTourPackageService;

    @InjectMocks
    private PublicTourSearchDataTool tool;

    @Test
    void matches_searchQuestions_notCountQuestions() {
        assertTrue(tool.matches("tìm tour đi đà lạt"));
        assertTrue(tool.matches("danh sách tour đi đà lạt dưới 3 triệu"));
        assertTrue(tool.matches("liệt kê tour ở hà nội"));
        assertTrue(tool.matches("liệt kê tất cả tour hiện tại"));
        assertTrue(tool.matches("hãy cho xem các tour hiện tại"));
        assertTrue(tool.matches("bên mình đang có tour nào vậy"));
        assertTrue(tool.matches("tour cho lớp 5 có những gì"));
        assertTrue(tool.matches("tour nào đắt nhất"));
        assertTrue(tool.matches("tour nào rẻ nhất"));
        assertTrue(tool.matches("tour nào phù hợp lớp 5"));
        assertTrue(tool.matches("thế lớp 1"));
        assertTrue(tool.matches("còn khối 5"));
        assertTrue(tool.matches("lớp 1 thì sao"));
        assertTrue(tool.matches("300 ngàn thì sao"));
        assertTrue(tool.matches("tầm 200k"));
        assertTrue(tool.matches("khoảng 300.000"));
        assertFalse(tool.matches("tour Lang co Duong Lam là tour nào"));
        assertFalse(tool.matches("tour STEM là gì"));
        assertFalse(tool.matches("tour thiên nhiên ba vì tối thiểu mấy em"));
        assertFalse(tool.matches("hiện tại có bao nhiêu tour"));
        assertFalse(tool.matches("chi tiết tour STEM"));
        // Brand FAQ must not be treated as catalog tour search (substring "tour" in VentourKids).
        assertFalse(tool.matches("VentourKids là gì?"));
        assertFalse(tool.matches("ventourkid là gì"));
        assertFalse(tool.matches("Ventour Kids không phải là gì?"));
        assertFalse(tool.matches("Ai có thể sử dụng VentourKids?"));
        assertFalse(tool.matches("giới thiệu về VentourKids"));
        assertTrue(tool.matches("tour của VentourKids cho lớp 5"));
    }

    @Test
    void execute_returnsTopResultsAndRefineHint() {
        when(publicTourPackageService.searchPublic(
                any(), any(), any(), any(), any(), any(), any()
        )).thenReturn(List.of(pkg("Tour Đà Lạt 2N1Đ"), pkg("Tour Đà Lạt STEM")));

        AiDataToolResult result = tool.execute(
                "giá tour đi Đà Lạt dưới 3 triệu",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(PublicTourSearchDataTool.CODE, result.toolCode());
        assertEquals(2, result.facts().get("matchCount"));
        assertEquals(false, result.facts().get("truncated"));
        assertTrue(result.factsSummary().contains("Tour Đà Lạt 2N1Đ") || result.factsSummary().contains("Tour Đà Lạt STEM"));
        verify(publicTourPackageService).searchPublic(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void execute_sortsByPriceForCheapestQuestion() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(
                        pkg("Tour A", 4_000_000L),
                        pkg("Tour B", 2_000_000L),
                        pkg("Tour C", 3_000_000L)
                ));

        AiDataToolResult result = tool.execute("tour nào rẻ nhất", AiQueryClientContext.anonymous("127.0.0.1"));
        @SuppressWarnings("unchecked")
        List<java.util.Map<String, Object>> tours = (List<java.util.Map<String, Object>>) result.facts().get("tours");

        assertEquals("Tour B", tours.get(0).get("tourName"));
        assertEquals("PRICE_ASC", result.facts().get("sortMode"));
    }

    @Test
    void execute_listAllQuestion_returnsAllWithoutTruncation() {
        List<PublicTourPackageResponse> tours = new ArrayList<>();
        for (int index = 1; index <= 9; index++) {
            tours.add(pkg("Tour " + index, 1_000_000L + index * 100_000L));
        }
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(tours);

        AiDataToolResult result = tool.execute("liệt kê tất cả các tour", AiQueryClientContext.anonymous("127.0.0.1"));

        assertEquals(9, result.facts().get("resultsShown"));
        assertEquals(false, result.facts().get("truncated"));
        assertEquals(true, result.facts().get("wantsAllResults"));
        assertTrue(result.factsSummary().contains("1. Tour 1"));
        assertTrue(result.hasFormattedAnswer());
        assertTrue(result.formattedAnswer().contains("1. **Tour 1**"));
        assertTrue(result.formattedAnswer().contains("\n2. **Tour 2**"));
        assertFalse(result.formattedAnswer().contains("VNĐ2."));
    }

    @Test
    void execute_grade6Question_matchesKhoiRanges() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(
                        pkgWithGrade("Ha Noi Heritage Discovery - Khoi 6", "Khoi 6", 350_000L),
                        pkgWithGrade("STEM Bao tang", "Khoi 6-7", 320_000L),
                        pkgWithGrade("Con Son", "Khoi 4-6", 270_000L),
                        pkgWithGrade("Lang nghe Bat Trang", "Khoi 3-5", 250_000L)
                ));

        AiDataToolResult result = tool.execute(
                "có tour nào cho học sinh lớp 6 không",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(3, result.facts().get("matchCount"));
        assertTrue(result.formattedAnswer().contains("Ha Noi Heritage Discovery - Khoi 6"));
        assertTrue(result.formattedAnswer().contains("STEM Bao tang"));
        assertTrue(result.formattedAnswer().contains("Con Son"));
        assertFalse(result.formattedAnswer().contains("Lang nghe Bat Trang"));
    }

    @Test
    void execute_gradeQuestion_doesNotMisparseCoAsDestination() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    Object destination = invocation.getArgument(2);
                    Object keyword = invocation.getArgument(6);
                    // Regression: old regex treated trailing "o" in "có" as destination preposition.
                    assertTrue(destination == null, "destination should be null but was: " + destination);
                    assertTrue(keyword == null, "keyword should be null but was: " + keyword);
                    return List.of(
                            pkgWithGrade("Ha Noi Heritage Discovery - Khoi 6", "Khoi 6", 350_000L),
                            pkgWithGrade("Lang nghe Bat Trang", "Khoi 3-5", 250_000L)
                    );
                });

        AiDataToolResult result = tool.execute(
                "có tour nào cho học sinh lớp 6 không",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(1, result.facts().get("matchCount"));
        assertTrue(result.formattedAnswer().contains("Ha Noi Heritage Discovery - Khoi 6"));
    }

    @Test
    void execute_priceAround100k_filtersBudgetTours() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    BigDecimal min = invocation.getArgument(4);
                    BigDecimal max = invocation.getArgument(5);
                    assertTrue(min != null && min.compareTo(BigDecimal.valueOf(50_000L)) == 0, "min=" + min);
                    assertTrue(max != null && max.compareTo(BigDecimal.valueOf(150_000L)) == 0, "max=" + max);
                    assertTrue(invocation.getArgument(6) == null, "keyword should be null");
                    return List.of(
                            pkgWithGrade("Tham quan các cơ sở của FPT", "Khối 1", 100_000L),
                            pkgWithGrade("Ha Noi Heritage Discovery - Khoi 6", "Khoi 6", 350_000L)
                    ).stream()
                            .filter(pkg -> pkg.basePrice().compareTo(min) >= 0 && pkg.basePrice().compareTo(max) <= 0)
                            .toList();
                });

        AiDataToolResult result = tool.execute(
                "có tour nào tầm 100k không",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(1, result.facts().get("matchCount"));
        assertTrue(result.formattedAnswer().contains("Tham quan các cơ sở của FPT"));
        assertFalse(result.formattedAnswer().contains("Ha Noi Heritage Discovery - Khoi 6"));
    }

    @Test
    void execute_priceAround200k_usesPlusMinus50kBand() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    BigDecimal min = invocation.getArgument(4);
                    BigDecimal max = invocation.getArgument(5);
                    assertTrue(min != null && min.compareTo(BigDecimal.valueOf(150_000L)) == 0, "min=" + min);
                    assertTrue(max != null && max.compareTo(BigDecimal.valueOf(250_000L)) == 0, "max=" + max);
                    return List.of(
                            pkgWithGrade("Lang nghe Bat Trang", "Khoi 3-5", 250_000L),
                            pkgWithGrade("Ha Noi Heritage Discovery - Khoi 6", "Khoi 6", 350_000L)
                    ).stream()
                            .filter(pkg -> pkg.basePrice().compareTo(min) >= 0 && pkg.basePrice().compareTo(max) <= 0)
                            .toList();
                });

        AiDataToolResult result = tool.execute(
                "có tour nào tầm 200k không",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(1, result.facts().get("matchCount"));
        assertTrue(result.formattedAnswer().contains("Lang nghe Bat Trang"));
        assertFalse(result.formattedAnswer().contains("Ha Noi Heritage Discovery - Khoi 6"));
    }

    @Test
    void execute_priceFollowUp300Ngan_listsAllInBandWithNewlines() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    BigDecimal min = invocation.getArgument(4);
                    BigDecimal max = invocation.getArgument(5);
                    assertTrue(min != null && min.compareTo(BigDecimal.valueOf(250_000L)) == 0, "min=" + min);
                    assertTrue(max != null && max.compareTo(BigDecimal.valueOf(350_000L)) == 0, "max=" + max);
                    return List.of(
                            pkgWithGrade("Lang nghe Bat Trang - Trai nghiem lam gom", "Khoi 3-5", 250_000L),
                            pkgWithGrade("Con Son - Kiep Bac", "Khoi 4-6", 270_000L),
                            pkgWithGrade("Lang co Duong Lam", "Khoi 4-5", 280_000L),
                            pkgWithGrade("Khu du lịch sinh thái", "Khoi 1-5", 300_000L),
                            pkgWithGrade("Hoa Lo & Bao tang Quan su", "Khoi 8-9", 300_000L),
                            pkgWithGrade("Ha Noi Heritage Discovery - Khoi 6", "Khoi 6", 350_000L),
                            pkgWithGrade("Tham quan các cơ sở của FPT", "Khối 1", 100_000L)
                    ).stream()
                            .filter(pkg -> pkg.basePrice().compareTo(min) >= 0 && pkg.basePrice().compareTo(max) <= 0)
                            .toList();
                });

        AiDataToolResult result = tool.execute("300 ngàn thì sao", AiQueryClientContext.anonymous("127.0.0.1"));

        assertEquals(6, result.facts().get("matchCount"));
        assertEquals(6, result.facts().get("resultsShown"));
        assertEquals("PRICE_NEAR", result.facts().get("sortMode"));
        String answer = result.formattedAnswer();
        assertTrue(answer.contains("Khu du lịch sinh thái"));
        assertTrue(answer.contains("Lang nghe Bat Trang"));
        assertTrue(answer.contains("Ha Noi Heritage Discovery - Khoi 6"));
        assertFalse(answer.contains("Tham quan các cơ sở của FPT"));
        // Backend-rendered list must keep item breaks (not "VNĐ2.").
        assertTrue(answer.contains("VNĐ\n\n2. ") || answer.contains("VNĐ\n\n2.**") || answer.matches("(?s).*VNĐ\\s*\\n+\\s*2\\..*"));
        assertFalse(answer.contains("VNĐ2."));
    }

    @Test
    void execute_grade1FollowUp_matchesKhoi1Tour() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(
                        pkgWithGrade("Tham quan các cơ sở của FPT", "Khối 1", 100_000L),
                        pkgWithGrade("Ha Noi Heritage Discovery - Khoi 6", "Khoi 6", 350_000L)
                ));

        AiDataToolResult result = tool.execute("thế lớp 1", AiQueryClientContext.anonymous("127.0.0.1"));

        assertEquals(1, result.facts().get("matchCount"));
        assertTrue(result.formattedAnswer().contains("Tham quan các cơ sở của FPT"));
        assertTrue(result.formattedAnswer().contains("Khối 1") || result.formattedAnswer().contains("Đối tượng"));
    }

    private PublicTourPackageResponse pkg(String name) {
        return pkg(name, 2_500_000L);
    }

    private PublicTourPackageResponse pkg(String name, long price) {
        return pkgWithGrade(name, "Lớp 5", price);
    }

    private PublicTourPackageResponse pkgWithGrade(String name, String grade, long price) {
        return new PublicTourPackageResponse(
                UUID.randomUUID(),
                name,
                grade,
                "Mô tả tour",
                2,
                30,
                40,
                BigDecimal.valueOf(price),
                List.of(),
                List.of("Đà Lạt"),
                List.of("STEM"),
                List.of(new PublicTourPackageResponse.PublicItineraryItemResponse(
                        UUID.randomUUID(), 1, LocalTime.of(8, 0), "NORMAL", "Tham quan", "Tham quan", "Đà Lạt", null))
        );
    }
}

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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicTourDetailDataToolTest {
    @Mock
    private PublicTourPackageService publicTourPackageService;

    @InjectMocks
    private PublicTourDetailDataTool tool;

    @Test
    void matches_detailQuestions_andBareTourName() {
        when(publicTourPackageService.searchPublic(null, null, null, null, null, null, null))
                .thenReturn(List.of(
                        sample("Thiên nhiên Ba Vì - Giáo dục môi trường"),
                        sample("Lang co Duong Lam - Kham pha van hoa Viet"),
                        sample("Tham quan các cơ sở của FPT", 30, 200)
                ));

        assertTrue(tool.matches("tour Đà Lạt có gì"));
        assertTrue(tool.matches("chi tiết tour STEM"));
        assertTrue(tool.matches("Thien nhien Ba Vi - Giao duc moi truong"));
        assertTrue(tool.matches("tour Lang co Duong Lam là tour nào"));
        assertTrue(tool.matches("tour STEM là gì"));
        assertTrue(tool.matches("tour thiên nhiên ba vì tối thiểu mấy em"));
        assertTrue(tool.matches("tour fpt tối đa mấy em học sinh"));
        assertFalse(tool.matches("bao nhiêu tour"));
        assertFalse(tool.matches("liệt kê tất cả các tour"));
        assertFalse(tool.matches("có tour nào tầm 200k không"));
        assertFalse(tool.matches("VentourKids là gì?"));
        assertFalse(tool.matches("ventourkid là gì"));
        assertFalse(tool.matches("giới thiệu về VentourKids"));
        // Account FAQ must not fuzzy-match destination tokens like "Co so luu tru..."
        assertFalse(tool.matches("tôi có thể đăng kí tài khoản được không"));
        assertFalse(tool.matches("tôi có thể đăng ký tài khoản được không?"));
        assertFalse(tool.matches("có đăng ký tài khoản được không?"));
    }

    @Test
    void matches_accountQuestion_doesNotFuzzyMatchCoSoDestination() {
        // Early FAQ exclude — must not consult catalog even when a "Co so..." destination exists.
        assertFalse(tool.matches("tôi có thể đăng kí tài khoản được không"));
        assertFalse(tool.matches("có thể tạo tài khoản không"));
        assertFalse(tool.matches("đăng nhập và quên mật khẩu như thế nào"));
    }

    @Test
    void execute_shortBrandCapacityMax_resolvesFptTour() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(
                        sample("Con Son - Kiep Bac"),
                        sample("Tham quan các cơ sở của FPT", 30, 200)
                ));

        AiDataToolResult result = tool.execute(
                "tour fpt tối đa mấy em học sinh",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(true, result.facts().get("found"));
        assertEquals("CAPACITY_MAX", result.facts().get("answerFocus"));
        assertEquals(200, result.facts().get("maxCapacity"));
        assertTrue(result.formattedAnswer().contains("200"));
        assertTrue(result.formattedAnswer().contains("FPT") || result.formattedAnswer().toLowerCase().contains("fpt"));
        assertEquals(1, AiTourSuggestionMapper.from(result).size());
    }

    @Test
    void execute_capacityMinQuestion_answersMinStudentsDirectly() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(
                        sample("Con Son - Kiep Bac"),
                        sample("Thiên nhiên Ba Vì - Giáo dục môi trường", 25, 40)
                ));

        AiDataToolResult result = tool.execute(
                "tour thiên nhiên ba vì tối thiểu mấy em",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(true, result.facts().get("found"));
        assertEquals("CAPACITY_MIN", result.facts().get("answerFocus"));
        assertEquals(25, result.facts().get("minCapacity"));
        assertTrue(result.formattedAnswer().contains("tối thiểu"));
        assertTrue(result.formattedAnswer().contains("25"));
        assertTrue(result.formattedAnswer().contains("tour gợi ý"));
        assertFalse(result.formattedAnswer().contains("Lịch trình tóm tắt"));
        assertEquals(1, AiTourSuggestionMapper.from(result).size());
    }

    @Test
    void execute_namedTourIdentityQuestion_returnsThatTour() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(
                        sample("Con Son - Kiep Bac - Hanh trinh lich su"),
                        sample("Lang co Duong Lam - Kham pha van hoa Viet"),
                        sample("Lang nghe Bat Trang - Trai nghiem lam gom")
                ));

        AiDataToolResult result = tool.execute(
                "tour Lang co Duong Lam là tour nào",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(true, result.facts().get("found"));
        assertEquals("Lang co Duong Lam - Kham pha van hoa Viet", result.facts().get("tourName"));
        assertTrue(result.formattedAnswer().contains("Lang co Duong Lam"));
        assertFalse(result.formattedAnswer().contains("tour tiêu biểu"));
    }

    @Test
    void execute_returnsFirstMatchedDetail() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(sample("Tour STEM Đà Lạt")));

        AiDataToolResult result = tool.execute("tour STEM có gì", AiQueryClientContext.anonymous("127.0.0.1"));

        assertEquals(PublicTourDetailDataTool.CODE, result.toolCode());
        assertEquals(true, result.facts().get("found"));
        assertEquals("Tour STEM Đà Lạt", result.facts().get("tourName"));
        assertTrue(result.hasFormattedAnswer());
        assertTrue(result.formattedAnswer().contains("Tour STEM Đà Lạt"));
    }

    @Test
    void execute_matchesBareUnaccentedTourName() {
        when(publicTourPackageService.searchPublic(null, null, null, null, null, null, null))
                .thenReturn(List.of(
                        sample("Con Sơn - Kiếp Bạc"),
                        sample("Thiên nhiên Ba Vì - Giáo dục môi trường")
                ));

        AiDataToolResult result = tool.execute(
                "Thien nhien Ba Vi - Giao duc moi truong",
                AiQueryClientContext.anonymous("127.0.0.1")
        );

        assertEquals(true, result.facts().get("found"));
        assertEquals("Thiên nhiên Ba Vì - Giáo dục môi trường", result.facts().get("tourName"));
        assertTrue(result.formattedAnswer().contains("Ba Vì") || result.formattedAnswer().contains("Ba Vi"));
    }

    @Test
    void execute_marksAmbiguousWhenManyToursMatch() {
        when(publicTourPackageService.searchPublic(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(sample("Tour STEM A"), sample("Tour STEM B")));

        AiDataToolResult result = tool.execute("chi tiết tour STEM", AiQueryClientContext.anonymous("127.0.0.1"));

        assertEquals(true, result.facts().get("ambiguous"));
        assertEquals(2, result.facts().get("candidateCount"));
    }

    private PublicTourPackageResponse sample(String name) {
        return sample(name, 30, 40);
    }

    private PublicTourPackageResponse sample(String name, int minCapacity, int maxCapacity) {
        return sampleWithDestinations(name, List.of("Đà Lạt"), minCapacity, maxCapacity);
    }

    private PublicTourPackageResponse sampleWithDestinations(String name, List<String> destinations) {
        return sampleWithDestinations(name, destinations, 30, 40);
    }

    private PublicTourPackageResponse sampleWithDestinations(
            String name,
            List<String> destinations,
            int minCapacity,
            int maxCapacity) {
        return new PublicTourPackageResponse(
                UUID.randomUUID(),
                name,
                "Lớp 5",
                "Mô tả demo",
                2,
                minCapacity,
                maxCapacity,
                BigDecimal.valueOf(2_000_000L),
                List.of(),
                destinations,
                List.of("STEM"),
                List.of(new PublicTourPackageResponse.PublicItineraryItemResponse(
                        UUID.randomUUID(), 1, LocalTime.of(8, 0), "NORMAL", "Check-in", "Check-in", destinations.get(0), null))
        );
    }
}

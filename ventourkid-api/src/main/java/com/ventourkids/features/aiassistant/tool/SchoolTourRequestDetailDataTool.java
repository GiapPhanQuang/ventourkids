package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.booking.service.SchoolTourRequestDetailService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Scoped booking/request detail for the authenticated school representative.
 */
@Component
@Order(1)
public class SchoolTourRequestDetailDataTool implements AiDataTool {
    public static final String CODE = "SCHOOL_TOUR_REQUEST_DETAIL";
    private static final int DEFAULT_LIMIT = 5;
    private static final Pattern MATCH_PATTERN = Pattern.compile(
            "(chi\\s+tiet|xem\\s+yeu\\s+cau|request\\s+detail|ma\\s+yeu\\s+cau|booking\\s+id).*(truong|booking|yeu\\s+cau)"
                    + "|(yeu\\s+cau|booking).*(chi\\s+tiet|cu\\s+the|gan\\s+nhat)"
                    + "|booking\\s+[0-9a-fA-F\\-]{6,}",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private final SchoolTourRequestDetailService detailService;

    public SchoolTourRequestDetailDataTool(SchoolTourRequestDetailService detailService) {
        this.detailService = detailService;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public Set<AiChatAudience> supportedAudiences() {
        return EnumSet.of(AiChatAudience.SCHOOL_REPRESENTATIVE);
    }

    @Override
    public boolean matches(String question) {
        String normalized = AiQuestionNormalizer.normalize(question);
        if (normalized.isBlank() || normalized.length() > 260) {
            return false;
        }
        return MATCH_PATTERN.matcher(normalized).find();
    }

    @Override
    public AiDataToolResult execute(String question, AiQueryClientContext context) {
        String keyword = extractKeyword(question);
        return detailService.findDetailsForAccount(context.accountId(), keyword, DEFAULT_LIMIT)
                .map(this::toResult)
                .orElseGet(() -> unauthorizedResult(keyword));
    }

    private AiDataToolResult toResult(SchoolTourRequestDetailService.SchoolTourRequestDetail detail) {
        List<Map<String, Object>> requests = detail.matchingRequests().stream()
                .map(request -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("bookingId", request.bookingId().toString());
                    if (request.tourPackageId() != null) {
                        row.put("tourPackageId", request.tourPackageId().toString());
                    }
                    row.put("tourName", request.tourName());
                    row.put("status", request.status());
                    row.put("desiredTourDate", request.desiredTourDate() != null ? request.desiredTourDate().toString() : null);
                    row.put("expectedStudentCount", request.expectedStudentCount());
                    row.put("targetGrade", request.targetGrade());
                    row.put("updatedAt", request.updatedAt());
                    return row;
                })
                .toList();
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("authorized", true);
        facts.put("schoolName", detail.schoolName());
        facts.put("totalScopedRequests", detail.totalScopedRequests());
        facts.put("returnedRequestCount", requests.size());
        facts.put("requests", requests);
        facts.put("scopeNote", "Chi hien thi yeu cau booking cua truong dang dang nhap.");

        String summary = "authorized=true; schoolName=" + (detail.schoolName() != null ? detail.schoolName() : "N/A")
                + "; totalScopedRequests=" + detail.totalScopedRequests()
                + "; returnedRequestCount=" + requests.size()
                + " (chi booking cua truong dang dang nhap; khong bao gom truong khac)";
        return new AiDataToolResult(CODE, facts, summary);
    }

    private AiDataToolResult unauthorizedResult(String keyword) {
        return new AiDataToolResult(
                CODE,
                Map.of(
                        "authorized", false,
                        "query", keyword == null ? "N/A" : keyword,
                        "returnedRequestCount", 0
                ),
                "authorized=false; khong tim thay ho so dai dien truong phu hop cho tai khoan dang dang nhap"
        );
    }

    private String extractKeyword(String question) {
        String normalized = AiQuestionNormalizer.normalize(question);
        String compact = normalized
                .replace("chi tiet", "")
                .replace("xem", "")
                .replace("yeu cau", "")
                .replace("booking", "")
                .replace("truong toi", "")
                .replace("cua truong", "")
                .replace("gan nhat", "")
                .replace("cu the", "")
                .replace("ma", "")
                .replace("id", "")
                .replaceAll("\\s+", " ")
                .trim();
        return compact.isBlank() ? null : compact;
    }
}

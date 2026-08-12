package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.booking.service.SchoolTourRequestSummaryService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Scoped booking summary for the authenticated school representative (JWT accountId only).
 */
@Component
@Order(1)
public class SchoolTourRequestSummaryDataTool implements AiDataTool {
    public static final String CODE = "SCHOOL_TOUR_REQUEST_SUMMARY";

    private static final Pattern MATCH_PATTERN = Pattern.compile(
            "(so|bao\\s+nhiieu|may)\\s+(yeu\\s+cau|don)\\s+(tour|dat\\s+tour|booking)"
                    + "|(yeu\\s+cau|don)\\s+(tour|dat\\s+tour|booking).*(cua\\s+truong|truong\\s+toi|toi\\s+da\\s+gui|da\\s+gui|cua\\s+toi)"
                    + "|(tour|booking|yeu\\s+cau).*(trang\\s+thai|tinh\\s+trang|tien\\s+do).*(cua\\s+truong|truong\\s+toi|cua\\s+toi|toi)"
                    + "|trang\\s+thai\\s+(yeu\\s+cau|don|booking)?\\s*(tour|dat\\s+tour)?"
                    + "|tien\\s+do\\s+(booking|yeu\\s+cau|don)?\\s*(tour|dat\\s+tour|hien\\s+tai)?"
                    + "|yeu\\s+cau\\s+(dat\\s+)?tour\\s+cua\\s+truong"
                    + "|how\\s+many\\s+(tour\\s+)?(requests?|bookings?).*(my\\s+school|school)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private final SchoolTourRequestSummaryService summaryService;

    public SchoolTourRequestSummaryDataTool(SchoolTourRequestSummaryService summaryService) {
        this.summaryService = summaryService;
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
        if (normalized.isEmpty() || normalized.length() > 200) {
            return false;
        }
        return MATCH_PATTERN.matcher(normalized).find();
    }

    @Override
    public AiDataToolResult execute(String question, AiQueryClientContext context) {
        return summaryService.summarizeForAccount(context.accountId())
                .map(this::toResult)
                .orElseGet(this::profileMissingResult);
    }

    private AiDataToolResult toResult(SchoolTourRequestSummaryService.SchoolTourRequestSummary summary) {
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("schoolName", summary.schoolName());
        facts.put("totalRequestCount", summary.totalRequestCount());
        facts.put("statusCounts", summary.statusCounts());
        String statusLine = summary.statusCounts().entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(", "));
        if (statusLine.isEmpty()) {
            statusLine = "khong co yeu cau nao";
        }
        String summaryText = "schoolName="
                + (summary.schoolName() != null ? summary.schoolName() : "N/A")
                + "; totalRequestCount=" + summary.totalRequestCount()
                + "; statusCounts={" + statusLine + "}"
                + " (chi yeu cau booking cua dai dien truong dang dang nhap, tai thoi diem truy van; khong bao gom truong khac)";
        return new AiDataToolResult(CODE, facts, summaryText);
    }

    private AiDataToolResult profileMissingResult() {
        Map<String, Object> facts = Map.of(
                "authorized", false,
                "totalRequestCount", 0L
        );
        return new AiDataToolResult(
                CODE,
                facts,
                "authorized=false; khong tim thay ho so dai dien truong cho tai khoan dang nhap"
        );
    }
}

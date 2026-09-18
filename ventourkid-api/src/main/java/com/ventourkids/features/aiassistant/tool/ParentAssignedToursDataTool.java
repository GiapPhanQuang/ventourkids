package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.roster.service.ParentAssignedTourQueryService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Tours assigned to verified linked children — scoped via JWT accountId only.
 */
@Component
@Order(1)
public class ParentAssignedToursDataTool implements AiDataTool {
    public static final String CODE = "PARENT_ASSIGNED_TOURS";

    private static final Pattern MATCH_PATTERN = Pattern.compile(
            "(tour|di\\s+tour).*(con\\s+toi|cua\\s+con|be\\s+toi|duoc\\s+gan|duoc\\s+phan)"
                    + "|(con\\s+toi|cua\\s+con|be\\s+toi).*(tour|di\\s+tour|duoc\\s+gan|duoc\\s+phan)"
                    + "|(gan|phan)\\s+tour.*(con|be)"
                    + "|tour\\s+cua\\s+con\\s+toi"
                    + "|con\\s+toi\\s+dang\\s+(di\\s+)?tour"
                    + "|which\\s+tours?.*(my\\s+child|children|kid)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private final ParentAssignedTourQueryService assignedTourQueryService;

    public ParentAssignedToursDataTool(ParentAssignedTourQueryService assignedTourQueryService) {
        this.assignedTourQueryService = assignedTourQueryService;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public Set<AiChatAudience> supportedAudiences() {
        return EnumSet.of(AiChatAudience.PARENT);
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
        return assignedTourQueryService.listForAccount(context.accountId())
                .map(this::toResult)
                .orElseGet(this::profileMissingResult);
    }

    private AiDataToolResult toResult(ParentAssignedTourQueryService.ParentAssignedTourSummary summary) {
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("linkedChildCount", summary.linkedChildCount());
        List<Map<String, Object>> tours = new ArrayList<>();
        for (ParentAssignedTourQueryService.AssignedTourFact tour : summary.assignedTours()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("childDisplayName", tour.childDisplayName());
            row.put("tourName", tour.tourName());
            row.put("status", tour.status());
            if (tour.tourStartDate() != null) {
                row.put("tourStartDate", tour.tourStartDate().toString());
            }
            tour.publicTourPackageId().ifPresent(id -> row.put("publicTourId", id.toString()));
            tours.add(row);
        }
        facts.put("assignedTours", tours);
        facts.put("assignedTourCount", tours.size());

        String tourLine = summary.assignedTours().stream()
                .map(tour -> tour.childDisplayName() + ": " + tour.tourName() + " (" + tour.status() + ")")
                .collect(Collectors.joining("; "));
        if (tourLine.isEmpty()) {
            tourLine = "khong co tour duoc gan";
        }
        String summaryText = "linkedChildCount=" + summary.linkedChildCount()
                + "; assignedTourCount=" + tours.size()
                + "; assignedTours={" + tourLine + "}"
                + " (chi tour cua con da lien ket xac minh voi phu huynh dang dang nhap; khong hien thi hoc sinh khac)";
        return new AiDataToolResult(CODE, facts, summaryText);
    }

    private AiDataToolResult profileMissingResult() {
        Map<String, Object> facts = Map.of(
                "authorized", false,
                "linkedChildCount", 0,
                "assignedTourCount", 0
        );
        return new AiDataToolResult(
                CODE,
                facts,
                "authorized=false; khong tim thay ho so phu huynh cho tai khoan dang nhap"
        );
    }
}

package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.dto.AiSuggestedTour;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds clickable tour suggestions from verified data-tool facts.
 */
public final class AiTourSuggestionMapper {
    private static final int MAX_SUGGESTIONS = 8;

    private AiTourSuggestionMapper() {
    }

    public static List<AiSuggestedTour> from(AiDataToolResult toolResult) {
        if (toolResult == null || toolResult.facts() == null || toolResult.facts().isEmpty()) {
            return List.of();
        }
        String code = toolResult.toolCode();
        Map<String, Object> facts = toolResult.facts();
        if (PublicTourSearchDataTool.CODE.equals(code)) {
            return fromPublicTourRows(facts.get("tours"));
        }
        if (PublicTourDetailDataTool.CODE.equals(code)) {
            return fromPublicDetail(facts);
        }
        if (PublicTourCountDataTool.CODE.equals(code)) {
            return fromPublicTourRows(facts.get("sampleTours"));
        }
        if (ParentAssignedToursDataTool.CODE.equals(code)) {
            return fromParentAssigned(facts.get("assignedTours"));
        }
        if (SchoolTourRequestDetailDataTool.CODE.equals(code)) {
            return fromSchoolRequests(facts.get("requests"));
        }
        return List.of();
    }

    private static List<AiSuggestedTour> fromPublicDetail(Map<String, Object> facts) {
        if (!isTruthy(facts.get("found"))) {
            return List.of();
        }
        String id = stringValue(facts.get("publicTourId"));
        String name = stringValue(facts.get("tourName"));
        if (id == null || name == null) {
            return List.of();
        }
        String destination = firstDestination(facts.get("destinationNames"));
        return List.of(AiSuggestedTour.publicPackage(id, name, stringValue(facts.get("priceFrom")), destination));
    }

    private static boolean isTruthy(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            return "true".equalsIgnoreCase(text.trim()) || "1".equals(text.trim());
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static List<AiSuggestedTour> fromPublicTourRows(Object raw) {
        if (!(raw instanceof List<?> rows) || rows.isEmpty()) {
            return List.of();
        }
        Map<String, AiSuggestedTour> unique = new LinkedHashMap<>();
        for (Object rowObj : rows) {
            if (!(rowObj instanceof Map<?, ?> row)) {
                continue;
            }
            String id = stringValue(row.get("publicTourId"));
            String name = stringValue(row.get("tourName"));
            if (id == null || name == null || unique.containsKey(id)) {
                continue;
            }
            unique.put(id, AiSuggestedTour.publicPackage(
                    id,
                    name,
                    stringValue(row.get("priceFrom")),
                    stringValue(row.get("destination"))
            ));
            if (unique.size() >= MAX_SUGGESTIONS) {
                break;
            }
        }
        return List.copyOf(unique.values());
    }

    @SuppressWarnings("unchecked")
    private static List<AiSuggestedTour> fromParentAssigned(Object raw) {
        if (!(raw instanceof List<?> rows) || rows.isEmpty()) {
            return List.of();
        }
        Map<String, AiSuggestedTour> unique = new LinkedHashMap<>();
        for (Object rowObj : rows) {
            if (!(rowObj instanceof Map<?, ?> row)) {
                continue;
            }
            String id = stringValue(row.get("publicTourId"));
            String name = stringValue(row.get("tourName"));
            if (id == null || name == null || unique.containsKey(id)) {
                continue;
            }
            unique.put(id, AiSuggestedTour.publicPackage(id, name, null, null));
            if (unique.size() >= MAX_SUGGESTIONS) {
                break;
            }
        }
        return List.copyOf(unique.values());
    }

    @SuppressWarnings("unchecked")
    private static List<AiSuggestedTour> fromSchoolRequests(Object raw) {
        if (!(raw instanceof List<?> rows) || rows.isEmpty()) {
            return List.of();
        }
        List<AiSuggestedTour> suggestions = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (Object rowObj : rows) {
            if (!(rowObj instanceof Map<?, ?> row)) {
                continue;
            }
            String packageId = stringValue(row.get("tourPackageId"));
            String tourName = stringValue(row.get("tourName"));
            if (packageId != null && tourName != null && !seen.containsKey("pkg:" + packageId)) {
                seen.put("pkg:" + packageId, true);
                suggestions.add(AiSuggestedTour.publicPackage(packageId, tourName, null, null));
            } else {
                String bookingId = stringValue(row.get("bookingId"));
                if (bookingId != null && tourName != null && !seen.containsKey("bk:" + bookingId)) {
                    seen.put("bk:" + bookingId, true);
                    suggestions.add(AiSuggestedTour.schoolBooking(bookingId, tourName));
                }
            }
            if (suggestions.size() >= MAX_SUGGESTIONS) {
                break;
            }
        }
        return List.copyOf(suggestions);
    }

    @SuppressWarnings("unchecked")
    private static String firstDestination(Object raw) {
        if (raw instanceof List<?> list && !list.isEmpty() && list.get(0) != null) {
            return list.get(0).toString();
        }
        return null;
    }

    private static String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }
}

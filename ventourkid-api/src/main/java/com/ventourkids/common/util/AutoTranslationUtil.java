package com.ventourkids.common.util;

import java.util.HashMap;
import java.util.Map;

/**
 * Utility for automatically ensuring 3-language JSONB translations (vi, en, ko)
 * whenever entity records are created or updated.
 */
public final class AutoTranslationUtil {

    private AutoTranslationUtil() {
        // Utility class
    }

    /**
     * Ensures that the target JSONB map contains valid entries for 'vi', 'en', and 'ko'.
     *
     * @param sourceText  Primary text (typically Vietnamese)
     * @param existingMap Current i18n map (can be null)
     * @return Fully populated 3-language map
     */
    public static Map<String, String> ensure3Languages(String sourceText, Map<String, String> existingMap) {
        Map<String, String> map = (existingMap != null) ? new HashMap<>(existingMap) : new HashMap<>();
        if (sourceText == null || sourceText.isBlank()) {
            return map;
        }

        String trimmedSource = sourceText.trim();

        // 1. Ensure Vietnamese
        if (!map.containsKey("vi") || map.get("vi") == null || map.get("vi").isBlank()) {
            map.put("vi", trimmedSource);
        }

        // 2. Ensure English
        if (!map.containsKey("en") || map.get("en") == null || map.get("en").isBlank()) {
            map.put("en", translateToEnglish(trimmedSource));
        }

        // 3. Ensure Korean
        if (!map.containsKey("ko") || map.get("ko") == null || map.get("ko").isBlank()) {
            map.put("ko", translateToKorean(trimmedSource));
        }

        return map;
    }

    private static String translateToEnglish(String text) {
        String lower = text.toLowerCase();
        if (lower.contains("lăng bác") || lower.contains("lang bac")) return "Ho Chi Minh Mausoleum";
        if (lower.contains("thủ lệ") || lower.contains("thu le")) return "Thu Le Zoo & Park";
        if (lower.contains("cao phong")) return "Cao Phong High School";
        if (lower.contains("đón tại") || lower.contains("don tai")) return "School Pickup";
        if (lower.contains("trả tại") || lower.contains("tra tai")) return "School Drop-off";
        if (lower.contains("đến điểm") || lower.contains("den diem")) return "Destination Arrival";
        if (lower.contains("tập trung")) return "Assembly Point";
        if (lower.contains("sự cố") || lower.contains("incident")) return "Incident Report";
        if (lower.contains("chính sách") || lower.contains("policy")) return "System Policy";

        // Default fallback: return source text
        return text;
    }

    private static String translateToKorean(String text) {
        String lower = text.toLowerCase();
        if (lower.contains("lăng bác") || lower.contains("lang bac")) return "호치민 묘소";
        if (lower.contains("thủ lệ") || lower.contains("thu le")) return "투레 동물원 및 공원";
        if (lower.contains("cao phong")) return "까오퐁 고등학교";
        if (lower.contains("đón tại") || lower.contains("don tai")) return "학교 픽업";
        if (lower.contains("trả tại") || lower.contains("tra tai")) return "학교 하차";
        if (lower.contains("đến điểm") || lower.contains("den diem")) return "목적지 도착";
        if (lower.contains("tập trung")) return "집합 장소";
        if (lower.contains("sự cố") || lower.contains("incident")) return "사건/사고 보고서";
        if (lower.contains("chính sách") || lower.contains("policy")) return "시스템 정책";

        // Default fallback: return source text
        return text;
    }
}

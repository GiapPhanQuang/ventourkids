package com.ventourkids.features.aiassistant.tool;

import java.util.regex.Pattern;

/**
 * Shared intent helpers so search/detail tools do not steal each other's questions.
 */
final class TourQuestionIntents {
    /**
     * "tour Lang co Duong Lam là tour nào", "tour STEM là gì", "giới thiệu tour Ba Vì".
     */
    static final Pattern NAMED_TOUR_IDENTITY = Pattern.compile(
            "\\btour\\s+.{2,120}?\\s+la\\s+(tour\\s+)?nao\\b"
                    + "|\\btour\\s+.{2,120}?\\s+la\\s+gi\\b"
                    + "|gioi\\s+thieu(\\s+ve)?\\s+tour\\s+.{2,120}"
                    + "|(day\\s+la|cho\\s+toi\\s+biet)\\s+tour\\s+.{2,120}",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /** Whole-word "tour" — brand "ventourkids" must NOT match. */
    private static final Pattern TOUR_WORD = Pattern.compile(
            "\\btour\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /** Platform brand mentions (FAQ/RAG), not catalog tour names. */
    private static final Pattern PLATFORM_BRAND = Pattern.compile(
            "\\bventour\\s*kids?\\b|\\bventourkids?\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /**
     * Account / auth / usage FAQ — must go to FAQ/RAG, not fuzzy tour matching.
     */
    private static final Pattern NON_TOUR_FAQ_TOPIC = Pattern.compile(
            "\\b(dang\\s*k[yi]|dang\\s+nhap|tai\\s+khoan|mat\\s+khau|quen\\s+mat\\s+khau|"
                    + "tao\\s+tai\\s+khoan|doi\\s+mat\\s+khau|dang\\s+xuat|"
                    + "chinh\\s+sach|bao\\s+mat|lien\\s+he|tu\\s+van)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /**
     * Capability / yes-no questions ("tôi có thể ... được không") are not bare tour titles.
     */
    private static final Pattern CAPABILITY_OR_YES_NO_QUESTION = Pattern.compile(
            "\\b(co\\s+the|duoc\\s+khong|co\\s+khong|phai\\s+khong|hay\\s+khong|"
                    + "la\\s+gi|nhu\\s+the\\s+nao|the\\s+nao)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /** Closed Vietnamese yes/no FAQs: "Có ... không?", "Phụ huynh có ... không?". */
    private static final Pattern CLOSED_YES_NO_QUESTION = Pattern.compile(
            "\\b(co|duoc)\\b.{0,160}\\bkhong\\s*[?!.…]*\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL
    );

    /**
     * Process / policy FAQ that may mention the word "tour" in prose.
     */
    private static final Pattern PROCESS_OR_POLICY_FAQ = Pattern.compile(
            "\\b(quy\\s+trinh|dien\\s+ra\\s+the\\s+nao|sau\\s+(khi\\s+)?tour|sau\\s+tour|"
                    + "ai\\s+xac\\s+nhan|phan\\s+hoi\\s+sau|xem\\s+duoc\\s+gi|con\\s+xem\\s+duoc|"
                    + "du\\s+lieu\\s+theo\\s+doi|theo\\s+doi\\s+the\\s+nao|mua\\s+tour\\s+truc\\s+tiep|"
                    + "yeu\\s+cau\\s+dat\\s+tour|dat\\s+tour\\s+(cap\\s+truong|chinh\\s+thuc)|"
                    + "dat\\s+tour.{0,40}the\\s+nao)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    /**
     * Explicit catalog browse/search — overrides FAQ deferral for "có tour nào ... không?".
     */
    private static final Pattern STRONG_CATALOG_INTENT = Pattern.compile(
            "\\b(tour\\s+nao|tim\\s+(goi\\s+)?tour|danh\\s+sach\\s+(goi\\s+)?tour|liet\\s+ke\\s+(goi\\s+)?tour|"
                    + "tour\\s+di\\b|tour\\s+o\\b|tour\\s+tai\\b|"
                    + "tour\\s+phu\\s+hop|tour\\s+thang\\b|gia\\s+tour|lich\\s+trinh\\s+tour|"
                    + "tour\\s+hien\\s+tai|cac\\s+tour\\b|dang\\s+co\\s+tour|cho\\s+xem.{0,40}\\btour\\b|"
                    + "bao\\s+nhieu\\s+(goi\\s+)?tour|may\\s+goi\\s+tour)\\b"
                    + "|\\btour\\b.{0,60}?\\bcho\\s+(lop|khoi)\\b"
                    + "|(which|find|list|show)\\s+.*\\btour\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private TourQuestionIntents() {
    }

    static boolean isNamedTourIdentityQuestion(String normalized) {
        return normalized != null && !normalized.isBlank() && NAMED_TOUR_IDENTITY.matcher(normalized).find();
    }

    static boolean containsTourWord(String normalized) {
        return normalized != null && TOUR_WORD.matcher(normalized).find();
    }

    /**
     * Brand FAQ like "VentourKids là gì?" — must not be routed to catalog search/detail.
     * Questions that also contain a real tour word (e.g. "tour của VentourKids") stay with tour tools.
     */
    static boolean isPlatformBrandFaqQuestion(String normalized) {
        if (normalized == null || normalized.isBlank()) {
            return false;
        }
        return PLATFORM_BRAND.matcher(normalized).find() && !containsTourWord(normalized);
    }

    static boolean isNonTourFaqTopic(String normalized) {
        return normalized != null && NON_TOUR_FAQ_TOPIC.matcher(normalized).find() && !containsTourWord(normalized);
    }

    /**
     * Bare fuzzy tour-name matching must not run on normal Q&A phrasing.
     */
    static boolean isCapabilityOrYesNoQuestion(String normalized) {
        return normalized != null && CAPABILITY_OR_YES_NO_QUESTION.matcher(normalized).find();
    }

    static boolean hasStrongCatalogIntent(String normalized) {
        return normalized != null && STRONG_CATALOG_INTENT.matcher(normalized).find();
    }

    /**
     * FAQ/knowledge questions that mention "tour" in prose must not be stolen by catalog tools,
     * unless the user is explicitly browsing/searching the published catalog.
     */
    static boolean shouldDeferToFaq(String normalized) {
        if (normalized == null || normalized.isBlank()) {
            return false;
        }
        if (isNamedTourIdentityQuestion(normalized)) {
            return false;
        }
        // Explicit catalog browse/search keeps tour tools, including "có tour nào ... không?".
        if (Pattern.compile(
                "\\btour\\s+nao\\b|\\b(liet\\s+ke|danh\\s+sach|tim)\\s+(goi\\s+)?tour\\b",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
        ).matcher(normalized).find()) {
            return false;
        }
        return isPlatformBrandFaqQuestion(normalized)
                || isNonTourFaqTopic(normalized)
                || isCapabilityOrYesNoQuestion(normalized)
                || CLOSED_YES_NO_QUESTION.matcher(normalized).find()
                || PROCESS_OR_POLICY_FAQ.matcher(normalized).find();
    }
}

package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Public catalog search (PUBLISHED only) with normalized, safe fields.
 */
@Component
@Order(80)
public class PublicTourSearchDataTool implements AiDataTool {
    public static final String CODE = "PUBLIC_TOUR_SEARCH";
    private static final int DEFAULT_MAX_RESULTS = 5;
    private static final int HARD_MAX_RESULTS = 30;
    private static final Pattern TOUR_SEARCH_INTENT = Pattern.compile(
            "(tour\\s+nao|tim\\s+tour|goi\\s+tour|danh\\s+sach\\s+tour|liet\\s+ke\\s+tour|tour\\s+di\\s+.+|gia\\s+tour|lich\\s+trinh\\s+tour|tour\\s+phu\\s+hop|tour\\s+thang\\s+\\d{1,2}|tour\\s+o\\s+.+|tour\\s+tai\\s+.+)"
                    + "|(which|find|list|show)\\s+.*tour",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final List<String> LIST_INTENT_TOKENS = List.of(
            "liet ke", "danh sach", "xem", "cho xem", "hien thi", "goi y", "tim", "tour nao", "co tour nao"
    );
    private static final List<String> TOUR_SCOPE_TOKENS = List.of(
            "tour", "goi tour", "tour hien tai", "tour cong khai", "tour dang co", "tat ca tour"
    );
    private static final List<String> DETAIL_ONLY_TOKENS = List.of(
            "chi tiet", "co gi", "the nao", "thong tin tour", "lich trinh", "gia cua tour",
            "toi thieu", "toi da", "si so", "suc chua", "may em", "bao nhieu em"
    );
    private static final Pattern SCOPED_EXCLUDE_PATTERN = Pattern.compile(
            "con\\s+toi|cua\\s+con|be\\s+toi|truong\\s+toi|cua\\s+truong|yeu\\s+cau|booking\\s+cua|duoc\\s+gan",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final String PRICE_UNIT = "trieu|k|nghin|ngan|vnd";
    private static final Pattern PRICE_UNDER_PATTERN = Pattern.compile(
            "(duoi|toi\\s+da|max(?:imum)?)\\s*(\\d+[\\d\\.,]*)\\s*(" + PRICE_UNIT + ")?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern PRICE_AROUND_PATTERN = Pattern.compile(
            "(tam|khoang|gia\\s+(?:tam|khoang)|budget|around)\\s*(\\d+[\\d\\.,]*)\\s*(" + PRICE_UNIT + ")?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern PRICE_BARE_K_PATTERN = Pattern.compile(
            "(?:gia\\s*)?(\\d+[\\d\\.,]*)\\s*(k|nghin|ngan|trieu)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern PRICE_DOTTED_AMOUNT_PATTERN = Pattern.compile(
            "(?:gia\\s*|tam\\s*|khoang\\s*)?(\\d{1,3}(?:[.,]\\d{3})+)\\s*(vnd)?\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern PRICE_FROM_TO_PATTERN = Pattern.compile(
            "(tu|from)\\s*(\\d+[\\d\\.,]*)\\s*(" + PRICE_UNIT + ")?\\s*(den|toi|to|-)\\s*(\\d+[\\d\\.,]*)\\s*("
                    + PRICE_UNIT + ")?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern DURATION_PATTERN = Pattern.compile(
            "(\\d{1,2})\\s*(ngay|days?)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern GRADE_PATTERN = Pattern.compile(
            "(?:lop|khoi|grade)\\s*(\\d{1,2})(?:\\s*[-–]\\s*(\\d{1,2}))?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern GRADE_RANGE_IN_TEXT = Pattern.compile(
            "(?:khoi|lop|grade)\\s*(\\d{1,2})\\s*[-–]\\s*(\\d{1,2})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern GRADE_SINGLE_IN_TEXT = Pattern.compile(
            "(?:khoi|lop|grade)\\s*(\\d{1,2})(?!\\s*[-–])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern MONTH_PATTERN = Pattern.compile(
            "thang\\s*(\\d{1,2})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    /** Follow-ups like "thế lớp 1", "còn khối 5", "lớp 1 thì sao" after a prior tour question. */
    private static final Pattern GRADE_FOLLOWUP_INTENT = Pattern.compile(
            "^(the|con|vay|thi|con\\s+ve|the\\s+con)?\\s*(lop|khoi|grade)\\s*\\d{1,2}"
                    + "(\\s*(thi\\s+sao|thi\\s+the\\s+nao|thi\\s+the|duoc\\s+khong|co\\s+khong|sao|the\\s+nao))?\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    /** Follow-ups like "300 ngàn thì sao", "tầm 200k", "khoảng 300.000". */
    private static final Pattern PRICE_FOLLOWUP_INTENT = Pattern.compile(
            "^(?:the|con|vay|thi|con\\s+ve|the\\s+con)?\\s*"
                    + "(?:"
                    + "(?:tam|khoang|gia)\\s*(?:\\d{1,3}(?:[.,]\\d{3})+|\\d+[\\d.,]*)\\s*(?:" + PRICE_UNIT + ")?"
                    + "|(?:\\d{1,3}(?:[.,]\\d{3})+)\\s*(?:vnd)?"
                    + "|\\d+[\\d.,]*\\s*(?:trieu|k|nghin|ngan)\\b"
                    + ")"
                    + "\\s*(?:thi\\s+sao|thi\\s+the\\s+nao|thi\\s+the|duoc\\s+khong|co\\s+khong|sao|the\\s+nao|khong)?\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final BigDecimal PRICE_AROUND_DELTA = BigDecimal.valueOf(50_000L);
    private static final List<String> ALL_RESULTS_TOKENS = List.of(
            "tat ca", "toan bo", "all tours", "all tour", "liet ke het", "liet ke tat ca", "day du"
    );

    private final PublicTourPackageService publicTourPackageService;

    public PublicTourSearchDataTool(PublicTourPackageService publicTourPackageService) {
        this.publicTourPackageService = publicTourPackageService;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public Set<AiChatAudience> supportedAudiences() {
        return EnumSet.allOf(AiChatAudience.class);
    }

    @Override
    public boolean matches(String question) {
        String normalized = AiQuestionNormalizer.normalize(question);
        if (normalized.isEmpty() || normalized.length() > 240) {
            return false;
        }
        if (SCOPED_EXCLUDE_PATTERN.matcher(normalized).find()) {
            return false;
        }
        // Keep named-tour identity questions for PUBLIC_TOUR_DETAIL.
        if (TourQuestionIntents.isNamedTourIdentityQuestion(normalized)) {
            return false;
        }
        // Keep count questions for PUBLIC_TOUR_COUNT.
        if (normalized.contains("bao nhieu") || normalized.contains("may goi")) {
            return false;
        }
        if (containsAny(normalized, DETAIL_ONLY_TOKENS)) {
            return false;
        }
        if (TOUR_SEARCH_INTENT.matcher(normalized).find()) {
            return true;
        }
        // Short grade follow-ups: "thế lớp 1", "còn khối 5", "lớp 1 thì sao"
        if (GRADE_FOLLOWUP_INTENT.matcher(normalized).matches() || isShortGradeOnlyQuestion(normalized)) {
            return true;
        }
        // Short price follow-ups: "300 ngàn thì sao", "tầm 200k", "khoảng 300.000"
        if (PRICE_FOLLOWUP_INTENT.matcher(normalized).matches() || isShortPriceOnlyQuestion(normalized)) {
            return true;
        }
        // Broad fallback: almost any public tour-related phrasing should still be understood.
        if (normalized.contains("tour") && !SCOPED_EXCLUDE_PATTERN.matcher(normalized).find()) {
            return true;
        }
        return containsAny(normalized, LIST_INTENT_TOKENS) && containsAny(normalized, TOUR_SCOPE_TOKENS);
    }

    private boolean isShortGradeOnlyQuestion(String normalized) {
        if (normalized.length() > 40) {
            return false;
        }
        if (normalized.contains("tour") || normalized.contains("booking") || normalized.contains("yeu cau")) {
            return false;
        }
        return GRADE_PATTERN.matcher(normalized).find();
    }

    private boolean isShortPriceOnlyQuestion(String normalized) {
        if (normalized.length() > 50) {
            return false;
        }
        if (normalized.contains("tour") || normalized.contains("booking") || normalized.contains("yeu cau")) {
            return false;
        }
        PriceRange prices = SearchFilter.extractPriceRange(normalized);
        return prices.min() != null || prices.max() != null;
    }

    @Override
    public AiDataToolResult execute(String question, AiQueryClientContext context) {
        SearchFilter filter = SearchFilter.from(question);
        boolean wantsAll = filter.wantsAllResults();
        // Grade in DB is like "Khoi 6" / "Khoi 4-6" — never pass exact "LOP 6" into service equals filter.
        List<PublicTourPackageResponse> matches = publicTourPackageService.searchPublic(
                null,
                filter.durationDays(),
                filter.destinationName(),
                null,
                filter.minPrice(),
                filter.maxPrice(),
                filter.keyword()
        );
        if (matches.isEmpty() && (filter.destinationName() != null || filter.keyword() != null)) {
            matches = publicTourPackageService.searchPublic(
                    null,
                    filter.durationDays(),
                    filter.destinationName(),
                    null,
                    filter.minPrice(),
                    filter.maxPrice(),
                    null
            );
        }
        if (filter.gradeNumber() != null) {
            matches = matches.stream()
                    .filter(pkg -> matchesGrade(pkg, filter.gradeNumber()))
                    .toList();
        }

        Comparator<PublicTourPackageResponse> comparator = filter.sortMode().comparator();
        if (filter.priceCenter() != null) {
            BigDecimal center = filter.priceCenter();
            comparator = Comparator
                    .comparing((PublicTourPackageResponse pkg) -> {
                        BigDecimal price = pkg.basePrice();
                        if (price == null) {
                            return BigDecimal.valueOf(Long.MAX_VALUE);
                        }
                        return price.subtract(center).abs();
                    })
                    .thenComparing(SortMode.DEFAULT.comparator());
        }
        List<PublicTourPackageResponse> ranked = matches.stream().sorted(comparator).toList();
        boolean filteredQuery = filter.minPrice() != null || filter.maxPrice() != null || filter.gradeNumber() != null;
        int resultLimit = (wantsAll || filteredQuery) ? HARD_MAX_RESULTS : DEFAULT_MAX_RESULTS;
        List<Map<String, Object>> topTours = ranked.stream()
                .limit(resultLimit)
                .map(this::toSafeFacts)
                .toList();
        boolean truncated = matches.size() > resultLimit;

        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("query", filter.rawSummary());
        facts.put("matchCount", matches.size());
        facts.put("resultsShown", topTours.size());
        facts.put("truncated", truncated);
        facts.put("wantsAllResults", wantsAll);
        facts.put("sortMode", filter.priceCenter() != null ? "PRICE_NEAR" : filter.sortMode().name());
        facts.put("tours", topTours);
        if (!ranked.isEmpty() && filter.sortMode() != SortMode.DEFAULT) {
            facts.put("topTour", toSafeFacts(ranked.get(0)));
        }
        if (filter.month() != null) {
            facts.put("requestedMonth", filter.month());
            facts.put("startDateNote", "He thong tour catalog hien chua luu ngay khoi hanh co dinh cho moi goi tour.");
        }
        String refineHint = truncated
                ? "co nhieu ket qua, hay bo sung dia diem/so ngay/muc gia/lop de thu hep"
                : "co the hoi them chi tiet theo ten tour hoac ma tour";
        String formattedAnswer = renderMarkdownList(
                topTours,
                matches.size(),
                truncated,
                wantsAll,
                filter.sortMode(),
                filter.priceCenter()
        );
        String tourFacts = topTours.isEmpty()
                ? "khong co ket qua phu hop"
                : java.util.stream.IntStream.range(0, topTours.size())
                        .mapToObj(index -> {
                            Map<String, Object> row = topTours.get(index);
                            String name = row.get("tourName") != null ? row.get("tourName").toString() : "N/A";
                            String destination = row.get("destination") != null ? row.get("destination").toString() : "N/A";
                            String price = row.get("priceFrom") != null ? row.get("priceFrom").toString() : "N/A";
                            return (index + 1) + ". " + name + " | destination=" + destination + " | priceFrom=" + price;
                        })
                        .collect(java.util.stream.Collectors.joining("\n"));
        String summary = "matchCount=" + matches.size()
                + "; shown=" + topTours.size()
                + "; truncated=" + truncated
                + "; wantsAllResults=" + wantsAll
                + "; sortMode=" + filter.sortMode().name()
                + "; tours=\n" + tourFacts
                + "; query={" + filter.rawSummary() + "}; refineHint=" + refineHint
                + " (chi goi tour PUBLISHED; khong bao gom thong tin noi bo hoac PII)";
        return new AiDataToolResult(CODE, facts, summary, formattedAnswer);
    }

    private boolean matchesGrade(PublicTourPackageResponse pkg, int grade) {
        String haystack = AiQuestionNormalizer.normalize(
                (pkg.targetGrade() == null ? "" : pkg.targetGrade()) + " " + (pkg.name() == null ? "" : pkg.name())
        );
        Matcher range = GRADE_RANGE_IN_TEXT.matcher(haystack);
        while (range.find()) {
            int from = Integer.parseInt(range.group(1));
            int to = Integer.parseInt(range.group(2));
            int low = Math.min(from, to);
            int high = Math.max(from, to);
            if (grade >= low && grade <= high) {
                return true;
            }
        }
        Matcher single = GRADE_SINGLE_IN_TEXT.matcher(haystack);
        while (single.find()) {
            if (Integer.parseInt(single.group(1)) == grade) {
                return true;
            }
        }
        return false;
    }

    private String renderMarkdownList(
            List<Map<String, Object>> tours,
            int matchCount,
            boolean truncated,
            boolean wantsAll,
            SortMode sortMode,
            BigDecimal priceCenter) {
        if (tours.isEmpty()) {
            return "Hiện không tìm thấy tour PUBLISHED phù hợp. Bạn có thể thử lại với địa điểm, lớp hoặc khoảng giá khác.";
        }

        String header;
        if (wantsAll && !truncated) {
            header = "Dưới đây là danh sách tất cả các tour hiện có (" + matchCount + " tour):";
        } else if (sortMode == SortMode.PRICE_ASC) {
            header = "Dưới đây là các tour theo thứ tự giá tăng dần (rẻ nhất trước):";
        } else if (sortMode == SortMode.PRICE_DESC) {
            header = "Dưới đây là các tour theo thứ tự giá giảm dần (đắt nhất trước):";
        } else if (priceCenter != null) {
            header = "Dưới đây là " + tours.size() + " tour có giá khoảng " + formatPrice(priceCenter) + ":";
        } else if (truncated) {
            header = "Hiện có " + matchCount + " tour đang được công bố. Dưới đây là " + tours.size() + " tour tiêu biểu:";
        } else {
            header = "Dưới đây là danh sách " + tours.size() + " tour phù hợp:";
        }

        StringBuilder body = new StringBuilder(header).append("\n\n");
        for (int index = 0; index < tours.size(); index++) {
            Map<String, Object> row = tours.get(index);
            String name = row.get("tourName") != null ? row.get("tourName").toString() : "N/A";
            String destination = row.get("destination") != null ? row.get("destination").toString() : "N/A";
            String price = formatPrice(row.get("priceFrom"));
            body.append(index + 1).append(". **").append(name).append("**\n");
            Object grade = row.get("targetGrade");
            if (grade != null) {
                body.append("   - Đối tượng: ").append(grade).append("\n");
            }
            body.append("   - Điểm đến: ").append(destination).append("\n");
            body.append("   - Giá từ: ").append(price).append("\n");
            if (index < tours.size() - 1) {
                body.append("\n");
            }
        }
        if (truncated) {
            body.append("\n\nBạn có thể hỏi \"liệt kê tất cả các tour\" để xem đầy đủ, hoặc thêm địa điểm/giá/lớp để thu hẹp.");
        } else {
            body.append("\n\nNếu bạn cần thông tin chi tiết về bất kỳ tour nào, hãy cho tôi biết tên tour.");
        }
        return body.toString();
    }

    private String formatPrice(Object priceRaw) {
        if (priceRaw == null) {
            return "N/A";
        }
        try {
            BigDecimal value = new BigDecimal(priceRaw.toString());
            return String.format(Locale.GERMANY, "%,.0f", value) + " VNĐ";
        } catch (NumberFormatException ignored) {
            return priceRaw + " VNĐ";
        }
    }

    private Map<String, Object> toSafeFacts(PublicTourPackageResponse pkg) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("publicTourId", pkg.id().toString());
        row.put("tourName", pkg.name());
        row.put("targetGrade", pkg.targetGrade());
        row.put("destination", pkg.destinationNames().isEmpty() ? null : pkg.destinationNames().get(0));
        row.put("destinationNames", pkg.destinationNames());
        row.put("durationDays", pkg.durationDays());
        row.put("priceFrom", pkg.basePrice() != null ? pkg.basePrice().toPlainString() : null);
        row.put("status", "PUBLISHED");
        row.put("startDate", null);
        row.put("summary", summarize(pkg.description()));
        return row;
    }

    private String summarize(String description) {
        if (description == null) {
            return null;
        }
        String compact = description.trim().replaceAll("\\s+", " ");
        if (compact.length() <= 160) {
            return compact;
        }
        return compact.substring(0, 157) + "...";
    }

    private record SearchFilter(
            String destinationName,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            BigDecimal priceCenter,
            Integer durationDays,
            Integer gradeNumber,
            Integer month,
            String keyword,
            SortMode sortMode,
            boolean wantsAllResults) {
        static SearchFilter from(String question) {
            String normalized = AiQuestionNormalizer.normalize(question);
            String destination = extractDestination(normalized);
            Integer days = extractDuration(normalized);
            Integer grade = extractGradeNumber(normalized);
            Integer month = extractMonth(normalized);
            PriceRange prices = extractPriceRange(normalized);
            String keyword = extractKeyword(
                    normalized,
                    destination,
                    grade,
                    prices.min() != null || prices.max() != null
            );
            SortMode sortMode = detectSortMode(normalized);
            boolean wantsAll = containsAnyToken(normalized, ALL_RESULTS_TOKENS);
            return new SearchFilter(
                    destination,
                    prices.min(),
                    prices.max(),
                    prices.center(),
                    days,
                    grade,
                    month,
                    keyword,
                    sortMode,
                    wantsAll
            );
        }

        String rawSummary() {
            return "destination=" + valueOf(destinationName)
                    + ", durationDays=" + valueOf(durationDays)
                    + ", gradeNumber=" + valueOf(gradeNumber)
                    + ", minPrice=" + valueOf(minPrice)
                    + ", maxPrice=" + valueOf(maxPrice)
                    + ", priceCenter=" + valueOf(priceCenter)
                    + ", month=" + valueOf(month)
                    + ", keyword=" + valueOf(keyword)
                    + ", sortMode=" + valueOf(sortMode)
                    + ", wantsAllResults=" + valueOf(wantsAllResults);
        }

        private static String valueOf(Object value) {
            return value == null ? "N/A" : value.toString();
        }

        private static String extractDestination(String normalized) {
            // Must not match the trailing "o" inside words like "co" ("có").
            Matcher matcher = Pattern.compile(
                    "(?:(?:^|\\s)tour\\s+(?:nao\\s+)?(?:di|o|tai)\\s+|(?:^|\\s)(?:o|tai|den)\\s+)([a-z0-9\\s]{2,40})",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
            ).matcher(normalized);
            if (matcher.find()) {
                String destination = sanitizeToken(matcher.group(1));
                if (destination != null) {
                    destination = destination
                            .replace("co gi", "")
                            .replace("re nhat", "")
                            .replace("dat nhat", "")
                            .replace("nao", "")
                            .replace("hoc sinh", "")
                            .replaceAll("(?:lop|khoi|grade)\\s*\\d{1,2}(?:\\s*[-–]\\s*\\d{1,2})?", "")
                            .replaceAll("\\b(cho|khong|co|cac|nhung|phu\\s+hop)\\b", "")
                            .trim();
                }
                return destination == null || destination.isBlank() || destination.length() < 2 ? null : destination;
            }
            return null;
        }

        private static Integer extractDuration(String normalized) {
            Matcher matcher = DURATION_PATTERN.matcher(normalized);
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
            return null;
        }

        private static Integer extractGradeNumber(String normalized) {
            Matcher matcher = GRADE_PATTERN.matcher(normalized);
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
            return null;
        }

        private static Integer extractMonth(String normalized) {
            Matcher matcher = MONTH_PATTERN.matcher(normalized);
            if (matcher.find()) {
                int month = Integer.parseInt(matcher.group(1));
                return month >= 1 && month <= 12 ? month : null;
            }
            return null;
        }

        static PriceRange extractPriceRange(String normalized) {
            Matcher between = PRICE_FROM_TO_PATTERN.matcher(normalized);
            if (between.find()) {
                BigDecimal min = parseMoney(between.group(2), between.group(3));
                BigDecimal max = parseMoney(between.group(5), between.group(6));
                return new PriceRange(min, max, null);
            }
            Matcher under = PRICE_UNDER_PATTERN.matcher(normalized);
            if (under.find()) {
                BigDecimal max = parseMoney(under.group(2), under.group(3));
                return new PriceRange(null, max, null);
            }
            Matcher around = PRICE_AROUND_PATTERN.matcher(normalized);
            if (around.find()) {
                BigDecimal center = parseMoney(around.group(2), around.group(3));
                if (center != null) {
                    return aroundBand(center);
                }
            }
            Matcher bare = PRICE_BARE_K_PATTERN.matcher(normalized);
            if (bare.find()) {
                BigDecimal center = parseMoney(bare.group(1), bare.group(2));
                if (center != null) {
                    return aroundBand(center);
                }
            }
            Matcher dotted = PRICE_DOTTED_AMOUNT_PATTERN.matcher(normalized);
            if (dotted.find()) {
                BigDecimal center = parseMoney(dotted.group(1), dotted.group(2));
                if (center != null) {
                    return aroundBand(center);
                }
            }
            return PriceRange.none();
        }

        private static PriceRange aroundBand(BigDecimal center) {
            BigDecimal min = center.subtract(PRICE_AROUND_DELTA).max(BigDecimal.ZERO);
            BigDecimal max = center.add(PRICE_AROUND_DELTA);
            return new PriceRange(min, max, center);
        }

        private static String extractKeyword(String normalized, String destination, Integer grade, boolean hasPriceFilter) {
            String compact = sanitizeToken(normalized);
            if (destination != null && compact.contains(destination)) {
                compact = compact.replace(destination, "").trim();
            }
            String keyword = compact
                    .replace("tour nao", "")
                    .replace("tim tour", "")
                    .replace("liet ke tour", "")
                    .replace("danh sach tour", "")
                    .replace("goi tour", "")
                    .replace("gia tour", "")
                    .replace("lich trinh tour", "")
                    .replace("tour phu hop", "")
                    .replace("tour dat nhat", "")
                    .replace("tour re nhat", "")
                    .replace("tour nao dat nhat", "")
                    .replace("tour nao re nhat", "")
                    .replace("hoc sinh", "")
                    .replace("phu hop", "")
                    .replace("hien tai", "")
                    .replace("tat ca", "")
                    .replace("toan bo", "")
                    .replace("co khong", "")
                    .replace("khong", "")
                    .replaceAll("(?:lop|khoi|grade)\\s*\\d{1,2}(?:\\s*[-–]\\s*\\d{1,2})?", "")
                    .replaceAll("(?:tam|khoang|duoi|toi\\s+da|gia)\\s*\\d+[\\d\\.,]*\\s*(?:" + PRICE_UNIT + ")?", "")
                    .replaceAll("\\d{1,3}(?:[.,]\\d{3})+\\s*(?:vnd)?\\b", "")
                    .replaceAll("\\d+[\\d\\.,]*\\s*(?:" + PRICE_UNIT + ")\\b", "")
                    .replaceAll("\\b(co|cho|nao|gi|ve|cac|nhung|duoi|tren|tam|khoang|gia|thi|sao|the)\\b", "")
                    .replaceAll("\\s+", " ")
                    .trim();
            // When user asks by grade/destination/price only, avoid leftover filler becoming a false name filter.
            if ((grade != null || hasPriceFilter) && (keyword.isBlank() || keyword.split("\\s+").length <= 2)) {
                return null;
            }
            if (keyword.isBlank()) {
                return null;
            }
            return keyword.length() > 64 ? keyword.substring(0, 64) : keyword;
        }

        private static SortMode detectSortMode(String normalized) {
            if (normalized.contains("dat nhat") || normalized.contains("gia cao nhat") || normalized.contains("expensive")) {
                return SortMode.PRICE_DESC;
            }
            if (normalized.contains("re nhat") || normalized.contains("gia thap nhat") || normalized.contains("cheapest")) {
                return SortMode.PRICE_ASC;
            }
            return SortMode.DEFAULT;
        }

        private static boolean containsAnyToken(String normalized, List<String> tokens) {
            for (String token : tokens) {
                if (normalized.contains(token)) {
                    return true;
                }
            }
            return false;
        }

        private static String sanitizeToken(String value) {
            String sanitized = value == null ? "" : value.trim().replaceAll("[^\\p{L}\\p{N}\\s]", " ");
            sanitized = sanitized.replaceAll("\\s+", " ").trim();
            return sanitized.isBlank() ? null : sanitized;
        }

        private static BigDecimal parseMoney(String amountRaw, String unitRaw) {
            if (amountRaw == null || amountRaw.isBlank()) {
                return null;
            }
            String raw = amountRaw.trim();
            BigDecimal value;
            // Vietnamese/US thousand separators: 300.000 or 1,200,000
            if (raw.matches("\\d{1,3}([.,]\\d{3})+")) {
                value = new BigDecimal(raw.replace(".", "").replace(",", ""));
            } else {
                String digits = raw.replace(",", ".").replaceAll("[^\\d.]", "");
                if (digits.isBlank()) {
                    return null;
                }
                value = new BigDecimal(digits);
            }
            String unit = unitRaw == null ? "" : unitRaw.toLowerCase(Locale.ROOT);
            if (unit.contains("trieu")) {
                return value.multiply(BigDecimal.valueOf(1_000_000L));
            }
            if (unit.equals("k") || unit.contains("nghin") || unit.contains("ngan")) {
                return value.multiply(BigDecimal.valueOf(1_000L));
            }
            return value;
        }
    }

    private record PriceRange(BigDecimal min, BigDecimal max, BigDecimal center) {
        static PriceRange none() {
            return new PriceRange(null, null, null);
        }
    }

    private enum SortMode {
        DEFAULT(Comparator.comparing(PublicTourPackageResponse::name, String.CASE_INSENSITIVE_ORDER)),
        PRICE_ASC(Comparator.comparing(
                pkg -> pkg.basePrice() != null ? pkg.basePrice() : BigDecimal.valueOf(Long.MAX_VALUE))),
        PRICE_DESC(Comparator.comparing(
                (PublicTourPackageResponse pkg) -> pkg.basePrice() != null ? pkg.basePrice() : BigDecimal.ZERO).reversed());

        private final Comparator<PublicTourPackageResponse> comparator;

        SortMode(Comparator<PublicTourPackageResponse> comparator) {
            this.comparator = comparator;
        }

        public Comparator<PublicTourPackageResponse> comparator() {
            return comparator;
        }
    }

    private boolean containsAny(String normalized, List<String> tokens) {
        for (String token : tokens) {
            if (normalized.contains(token)) {
                return true;
            }
        }
        return false;
    }
}

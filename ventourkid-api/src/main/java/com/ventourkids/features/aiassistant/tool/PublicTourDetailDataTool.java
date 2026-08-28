package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.tourcatalog.service.PublicTourPackageService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Public tour detail lookup for one named/identified package.
 * Also accepts bare tour names (follow-up after "cho tôi biết tên tour").
 */
@Component
@Order(70)
public class PublicTourDetailDataTool implements AiDataTool {
    public static final String CODE = "PUBLIC_TOUR_DETAIL";
    private static final Pattern DETAIL_INTENT = Pattern.compile(
            "(chi\\s+tiet|co\\s+gi|thong\\s+tin\\s+(tour|goi)|lich\\s+trinh|gia\\s+(cua\\s+)?tour|dieu\\s+kien).*(tour)?"
                    + "|tour\\s+.+(co\\s+gi|the\\s+nao)"
                    + "|detail\\s+.*tour"
                    + "|(noi\\s+dung|mo\\s+ta|lich\\s+trinh)\\s+(cua\\s+)?(tour\\s+)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern CAPACITY_FOCUS = Pattern.compile(
            "toi\\s+thieu|toi\\s+da|si\\s+so|suc\\s+chua"
                    + "|so\\s+luong(\\s+(hoc\\s+sinh|em|toi\\s+thieu|toi\\s+da))?"
                    + "|may\\s+(em|hoc\\s+sinh)|bao\\s+nhieu\\s+(em|hoc\\s+sinh)"
                    + "|min(?:imum)?\\s*(students?|capacity)|max(?:imum)?\\s*(students?|capacity)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern LIST_OR_COUNT_PATTERN = Pattern.compile(
            "liet\\s+ke|danh\\s+sach|tat\\s+ca|toan\\s+bo|bao\\s+nhieu|may\\s+goi|tour\\s+nao|tim\\s+tour",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern SCOPED_EXCLUDE_PATTERN = Pattern.compile(
            "con\\s+toi|cua\\s+con|be\\s+toi|truong\\s+toi|cua\\s+truong|yeu\\s+cau|booking\\s+cua|duoc\\s+gan",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    );

    private final PublicTourPackageService publicTourPackageService;

    public PublicTourDetailDataTool(PublicTourPackageService publicTourPackageService) {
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
        if (normalized.isBlank() || normalized.length() > 260) {
            return false;
        }
        if (normalized.contains("bao nhieu") || normalized.contains("may goi")) {
            return false;
        }
        if (SCOPED_EXCLUDE_PATTERN.matcher(normalized).find()) {
            return false;
        }
        if (TourQuestionIntents.shouldDeferToFaq(normalized)) {
            return false;
        }
        // "tour Lang co Duong Lam là tour nào" — identity lookup, not catalog list.
        if (TourQuestionIntents.isNamedTourIdentityQuestion(normalized)) {
            return true;
        }
        // "tour fpt / ba vì tối thiểu mấy em" — capacity Q&A for a named tour (short brands OK).
        if (CAPACITY_FOCUS.matcher(normalized).find()) {
            return hasResolvableTourKeyword(extractKeyword(question));
        }
        if (DETAIL_INTENT.matcher(normalized).find()) {
            // FAQ prose with "chi tiết"/"thế nào" is deferred above; catalog detail needs tour signal.
            return TourQuestionIntents.containsTourWord(normalized)
                    || hasResolvableTourKeyword(extractKeyword(question));
        }
        // Bare tour title follow-up: "Thien nhien Ba Vi - Giao duc moi truong"
        if (LIST_OR_COUNT_PATTERN.matcher(normalized).find()) {
            return false;
        }
        // Leave short grade follow-ups ("thế lớp 1") for PUBLIC_TOUR_SEARCH.
        if (normalized.matches("^(the|con|vay|thi|con\\s+ve|the\\s+con)?\\s*(lop|khoi|grade)\\s*\\d{1,2}(\\s*(thi\\s+sao|thi\\s+the\\s+nao|duoc\\s+khong|co\\s+khong|sao|the\\s+nao))?\\s*$")
                || (normalized.length() <= 40 && !TourQuestionIntents.containsTourWord(normalized)
                && normalized.matches(".*\\b(lop|khoi|grade)\\s*\\d{1,2}\\b.*"))) {
            return false;
        }
        // Leave short price follow-ups ("300 ngàn thì sao", "tầm 200k") for PUBLIC_TOUR_SEARCH.
        if (normalized.matches("^(?:the|con|vay|thi|con\\s+ve|the\\s+con)?\\s*"
                + "(?:(?:tam|khoang|gia)\\s*(?:\\d{1,3}(?:[.,]\\d{3})+|\\d+[\\d.,]*)\\s*(?:trieu|k|nghin|ngan|vnd)?"
                + "|(?:\\d{1,3}(?:[.,]\\d{3})+)\\s*(?:vnd)?"
                + "|\\d+[\\d.,]*\\s*(?:trieu|k|nghin|ngan)\\b)"
                + "\\s*(?:thi\\s+sao|thi\\s+the\\s+nao|duoc\\s+khong|co\\s+khong|sao|the\\s+nao|khong)?\\s*$")) {
            return false;
        }
        // "tôi có thể ... được không?" is FAQ/capability — not a pasted tour title.
        if (TourQuestionIntents.isCapabilityOrYesNoQuestion(normalized)) {
            return false;
        }
        return hasResolvableTourKeyword(extractKeyword(question));
    }

    private boolean hasResolvableTourKeyword(String keyword) {
        if (keyword == null) {
            return false;
        }
        String compact = keyword.trim();
        // Allow short brand tokens like "fpt" when they uniquely resolve in catalog.
        if (compact.length() < 2) {
            return false;
        }
        return !findCandidates(compact).isEmpty();
    }

    @Override
    public AiDataToolResult execute(String question, AiQueryClientContext context) {
        String keyword = extractKeyword(question);
        PublicTourPackageResponse selected = tryFindById(keyword);
        List<PublicTourPackageResponse> candidates = List.of();
        if (selected == null && keyword != null) {
            candidates = findCandidates(keyword);
            if (!candidates.isEmpty()) {
                selected = candidates.get(0);
            }
        }

        if (selected == null) {
            String notFound = "Xin lỗi, tôi chưa tìm thấy tour PUBLISHED khớp với \""
                    + (keyword != null ? keyword : question.trim())
                    + "\". Bạn có thể gửi đúng tên tour trong danh sách, hoặc hỏi \"liệt kê tất cả các tour\".";
            return new AiDataToolResult(
                    CODE,
                    Map.of(
                            "found", false,
                            "query", keyword != null ? keyword : question.trim()
                    ),
                    "found=false; khong tim thay goi tour PUBLISHED phu hop",
                    notFound
            );
        }

        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("found", true);
        facts.put("publicTourId", selected.id().toString());
        facts.put("tourName", selected.name());
        facts.put("targetGrade", selected.targetGrade());
        facts.put("description", safeText(selected.description(), 500));
        facts.put("durationDays", selected.durationDays());
        facts.put("minCapacity", selected.minCapacity());
        facts.put("maxCapacity", selected.maxCapacity());
        facts.put("priceFrom", selected.basePrice() != null ? selected.basePrice().toPlainString() : null);
        facts.put("status", "PUBLISHED");
        facts.put("destinationNames", selected.destinationNames());
        facts.put("tagNames", selected.tagNames());
        AnswerFocus focus = detectFocus(question);
        facts.put("answerFocus", focus.name());
        facts.put("itineraryHighlights", selected.itineraryItems().stream().limit(5).map(item -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("dayNo", item.dayNo());
            row.put("timeOfDay", item.timeOfDay() != null ? item.timeOfDay().toString() : null);
            row.put("kind", item.kind());
            row.put("title", item.title());
            row.put("activity", item.activityName());
            row.put("destination", item.destinationName());
            return row;
        }).toList());
        facts.put("conditionsNote", "Chi tiet gia/chinh sach dat cho chi co trong kenh booking chinh thuc.");
        if (candidates.size() > 1) {
            facts.put("ambiguous", true);
            facts.put("candidateCount", candidates.size());
        }

        String summary = "found=true; tourName=" + selected.name()
                + "; publicTourId=" + selected.id()
                + "; minCapacity=" + (selected.minCapacity() != null ? selected.minCapacity() : "N/A")
                + "; maxCapacity=" + (selected.maxCapacity() != null ? selected.maxCapacity() : "N/A")
                + "; answerFocus=" + focus.name()
                + "; destinationCount=" + selected.destinationNames().size()
                + "; itineraryPreview=" + Math.min(5, selected.itineraryItems().size())
                + " (chi goi tour PUBLISHED; khong tiet lo du lieu noi bo)";
        return new AiDataToolResult(
                CODE,
                facts,
                summary,
                renderMarkdown(selected, candidates.size() > 1, focus)
        );
    }

    private AnswerFocus detectFocus(String question) {
        String normalized = AiQuestionNormalizer.normalize(question);
        if (!CAPACITY_FOCUS.matcher(normalized).find()) {
            return AnswerFocus.FULL;
        }
        boolean asksMin = normalized.contains("toi thieu")
                || normalized.contains("min ")
                || normalized.matches(".*\\bmin(imum)?\\b.*");
        boolean asksMax = normalized.contains("toi da")
                || normalized.contains("max ")
                || normalized.matches(".*\\bmax(imum)?\\b.*");
        if (asksMin && !asksMax) {
            return AnswerFocus.CAPACITY_MIN;
        }
        if (asksMax && !asksMin) {
            return AnswerFocus.CAPACITY_MAX;
        }
        return AnswerFocus.CAPACITY;
    }

    private String renderMarkdown(PublicTourPackageResponse tour, boolean ambiguous, AnswerFocus focus) {
        if (focus == AnswerFocus.CAPACITY_MIN
                || focus == AnswerFocus.CAPACITY_MAX
                || focus == AnswerFocus.CAPACITY) {
            return renderCapacityAnswer(tour, ambiguous, focus);
        }

        StringBuilder body = new StringBuilder();
        body.append("**").append(tour.name()).append("**\n\n");
        if (tour.description() != null && !tour.description().isBlank()) {
            body.append(safeText(tour.description(), 500)).append("\n\n");
        }
        body.append("- Điểm đến: ").append(joinOrNa(tour.destinationNames())).append("\n");
        body.append("- Thời lượng: ").append(tour.durationDays() != null ? tour.durationDays() + " ngày" : "N/A").append("\n");
        body.append("- Đối tượng: ").append(tour.targetGrade() != null ? tour.targetGrade() : "N/A").append("\n");
        body.append("- Sĩ số: ").append(formatCapacityRange(tour.minCapacity(), tour.maxCapacity())).append("\n");
        body.append("- Giá từ: ").append(formatPrice(tour.basePrice())).append("\n");
        body.append("- Trạng thái: PUBLISHED\n");
        if (tour.tagNames() != null && !tour.tagNames().isEmpty()) {
            body.append("- Tags: ").append(String.join(", ", tour.tagNames())).append("\n");
        }
        if (tour.itineraryItems() != null && !tour.itineraryItems().isEmpty()) {
            body.append("\nLịch trình tóm tắt:\n");
            tour.itineraryItems().stream().limit(5).forEach(item -> {
                body.append("- Ngày ").append(item.dayNo());
                if (item.timeOfDay() != null) {
                    body.append(" (").append(item.timeOfDay()).append(")");
                }
                body.append(": ").append(item.title() != null ? item.title() : "Hoạt động");
                if (item.destinationName() != null) {
                    body.append(" — ").append(item.destinationName());
                }
                body.append("\n");
            });
        }
        if (ambiguous) {
            body.append("\nLưu ý: có nhiều tour tên gần giống; đây là kết quả khớp nhất. "
                    + "Bạn có thể gửi thêm từ khóa nếu chưa đúng tour mong muốn.");
        }
        return body.toString().trim();
    }

    private String renderCapacityAnswer(PublicTourPackageResponse tour, boolean ambiguous, AnswerFocus focus) {
        StringBuilder body = new StringBuilder();
        body.append("**").append(tour.name()).append("**\n\n");
        if (focus == AnswerFocus.CAPACITY_MIN) {
            if (tour.minCapacity() != null) {
                body.append("Tour này yêu cầu tối thiểu **")
                        .append(tour.minCapacity())
                        .append(" học sinh**");
                if (tour.maxCapacity() != null) {
                    body.append(" (tối đa ").append(tour.maxCapacity()).append(")");
                }
                body.append(".\n");
            } else {
                body.append("Hiện chưa có thông tin sĩ số tối thiểu công bố cho tour này.\n");
            }
        } else if (focus == AnswerFocus.CAPACITY_MAX) {
            if (tour.maxCapacity() != null) {
                body.append("Tour này nhận tối đa **")
                        .append(tour.maxCapacity())
                        .append(" học sinh**");
                if (tour.minCapacity() != null) {
                    body.append(" (tối thiểu ").append(tour.minCapacity()).append(")");
                }
                body.append(".\n");
            } else {
                body.append("Hiện chưa có thông tin sĩ số tối đa công bố cho tour này.\n");
            }
        } else {
            body.append("Sĩ số của tour: ").append(formatCapacityRange(tour.minCapacity(), tour.maxCapacity())).append(".\n");
        }
        if (tour.targetGrade() != null && !tour.targetGrade().isBlank()) {
            body.append("- Đối tượng: ").append(tour.targetGrade().trim()).append("\n");
        }
        body.append("\nBạn có thể bấm tour gợi ý bên dưới để xem chi tiết đầy đủ.");
        if (ambiguous) {
            body.append("\n\nLưu ý: có nhiều tour tên gần giống; đây là kết quả khớp nhất.");
        }
        return body.toString().trim();
    }

    private String formatCapacityRange(Integer minCapacity, Integer maxCapacity) {
        if (minCapacity == null && maxCapacity == null) {
            return "chưa công bố";
        }
        if (minCapacity != null && maxCapacity != null) {
            return "tối thiểu " + minCapacity + " — tối đa " + maxCapacity + " học sinh";
        }
        if (minCapacity != null) {
            return "tối thiểu " + minCapacity + " học sinh";
        }
        return "tối đa " + maxCapacity + " học sinh";
    }

    private List<PublicTourPackageResponse> findCandidates(String keyword) {
        String needle = AiQuestionNormalizer.normalize(keyword);
        if (needle.isBlank()) {
            return List.of();
        }
        List<PublicTourPackageResponse> all = publicTourPackageService.searchPublic(
                null, null, null, null, null, null, null
        );
        List<ScoredTour> scored = new ArrayList<>();
        for (PublicTourPackageResponse pkg : all) {
            int score = scoreMatch(needle, pkg);
            if (score > 0) {
                scored.add(new ScoredTour(pkg, score));
            }
        }
        scored.sort(Comparator.comparingInt(ScoredTour::score).reversed()
                .thenComparing(item -> item.tour().name(), String.CASE_INSENSITIVE_ORDER));
        return scored.stream().map(ScoredTour::tour).limit(5).toList();
    }

    private int scoreMatch(String needle, PublicTourPackageResponse pkg) {
        String name = AiQuestionNormalizer.normalize(pkg.name());
        if (name.isBlank() || needle == null || needle.isBlank()) {
            return 0;
        }
        if (name.equals(needle)) {
            return 1000;
        }
        // Short brand tokens ("fpt"): require whole-word / contiguous hit, not loose token ratio.
        if (needle.length() <= 4) {
            if ((" " + name + " ").contains(" " + needle + " ") || name.contains(needle)) {
                return 900;
            }
            String destinations = AiQuestionNormalizer.normalize(String.join(" ", pkg.destinationNames()));
            if ((" " + destinations + " ").contains(" " + needle + " ") || destinations.contains(needle)) {
                return 700;
            }
            return 0;
        }
        if (name.contains(needle) || needle.contains(name)) {
            return 800;
        }
        Set<String> needleTokens = tokenSet(needle);
        Set<String> nameTokens = tokenSet(name);
        if (needleTokens.isEmpty() || nameTokens.isEmpty()) {
            return 0;
        }
        long overlap = needleTokens.stream().filter(nameTokens::contains).count();
        if (overlap == 0) {
            // Also try destination names for bare queries like "Ba Vi"
            String destinations = AiQuestionNormalizer.normalize(String.join(" ", pkg.destinationNames()));
            Set<String> destTokens = tokenSet(destinations);
            overlap = needleTokens.stream().filter(destTokens::contains).count();
            // Require at least 2 meaningful overlapping tokens — a lone "co" must not
            // match destinations like "Co so luu tru doan Ninh Binh".
            if (overlap < 2) {
                return 0;
            }
            return (int) (overlap * 40);
        }
        // Prefer majority token overlap for titles.
        double ratio = (double) overlap / Math.max(needleTokens.size(), 1);
        if (ratio < 0.5 && overlap < 2) {
            return 0;
        }
        return (int) (overlap * 100 + ratio * 50);
    }

    private Set<String> tokenSet(String value) {
        return java.util.Arrays.stream(value.split("\\s+"))
                .map(String::trim)
                .filter(token -> token.length() >= 2)
                .filter(token -> !Set.of(
                        "tour", "goi", "cua", "va", "the", "cho", "tai", "o", "di",
                        "toi", "thieu", "da", "may", "em", "hoc", "sinh", "si", "so", "luong",
                        "co", "duoc", "khong", "dang", "ki", "ky", "khoan", "minh", "ban",
                        "nhe", "voi", "hay", "hoac", "mot", "nhung", "cac", "nhu"
                ).contains(token))
                .collect(Collectors.toSet());
    }

    private PublicTourPackageResponse tryFindById(String keyword) {
        if (keyword == null) {
            return null;
        }
        Matcher matcher = UUID_PATTERN.matcher(keyword);
        if (!matcher.find()) {
            return null;
        }
        UUID id = UUID.fromString(matcher.group());
        try {
            return publicTourPackageService.findPublicById(id);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private String extractKeyword(String question) {
        String normalized = AiQuestionNormalizer.normalize(question);
        String stripped = normalized
                .replace("chi tiet", "")
                .replace("thong tin", "")
                .replace("lich trinh", "")
                .replace("dieu kien", "")
                .replace("mo ta", "")
                .replace("noi dung", "")
                .replace("gia tour", "")
                .replace("gioi thieu ve", "")
                .replace("gioi thieu", "")
                .replace("cho toi biet", "")
                .replace("day la", "")
                .replace("la tour nao", "")
                .replace("tour nao", "")
                .replace("la gi", "")
                .replace("co gi", "")
                .replace("the nao", "")
                .replace("nhu the nao", "")
                .replace("toi thieu", "")
                .replace("toi da", "")
                .replace("si so", "")
                .replace("suc chua", "")
                .replace("so luong", "")
                .replace("hoc sinh", "")
                .replace("bao nhieu", "")
                .replace("may em", "")
                .replaceAll("\\btour\\b", " ")
                .replaceAll("\\b(la|nao|gi|ve|cua|cho|toi|biet|day|em|may|min|max|minimum|maximum|students?|capacity)\\b", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return stripped.isBlank() ? null : stripped;
    }

    private String safeText(String raw, int maxLength) {
        if (raw == null) {
            return null;
        }
        String compact = raw.trim().replaceAll("\\s+", " ");
        if (compact.length() <= maxLength) {
            return compact;
        }
        return compact.substring(0, maxLength - 3) + "...";
    }

    private String joinOrNa(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "N/A";
        }
        return String.join(", ", values);
    }

    private String formatPrice(BigDecimal price) {
        if (price == null) {
            return "N/A";
        }
        return String.format(Locale.GERMANY, "%,.0f", price) + " VNĐ";
    }

    private record ScoredTour(PublicTourPackageResponse tour, int score) {
    }

    private enum AnswerFocus {
        FULL,
        CAPACITY,
        CAPACITY_MIN,
        CAPACITY_MAX
    }
}

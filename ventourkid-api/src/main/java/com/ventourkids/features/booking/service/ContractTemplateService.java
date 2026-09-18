package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateStatus;
import com.ventourkids.features.booking.dto.ContractTemplateResponse;
import com.ventourkids.features.booking.dto.PublishContractTemplateRequest;
import com.ventourkids.features.booking.pricing.ProposalMoney;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ContractTemplateService {

    public static final Set<String> PLACEHOLDER_CATALOG = Set.of(
            "ten_truong", "nguoi_lien_he", "chuc_vu_a", "dien_thoai_a",
            "ten_cong_ty", "dai_dien_b", "chuc_vu_b", "dien_thoai_b", "mst_b", "dia_chi_b",
            "khoi_lop", "so_hoc_sinh", "so_giao_vien", "so_phu_huynh",
            "ngay_tham_quan", "don_gia", "don_gia_gv", "don_gia_ph",
            "thanh_tien_hs", "thanh_tien_gv", "thanh_tien_ph",
            "tong_gia_tri", "phan_tram_coc",
            "tien_coc", "danh_sach_hoat_dong", "thong_tin_khac",
            "tom_tat_chinh_sach_huy");

    /** Tên pháp nhân mặc định cho {{ten_cong_ty}}. */
    static final String COMPANY_NAME = "CÔNG TY VENTOURKIDS";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([\\s\\S]*?)}}");
    private static final String BLANK = "................";
    private static final Pattern HTML_TAG = Pattern.compile("(?i)<[^>]*>");

    private final ContractTemplateRepository contractTemplateRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final ActivityRepository activityRepository;

    /** Thông tin người đại diện ký hợp đồng của Bên B — CÔNG TY (hằng số thực tế, không đổi theo
     * từng hợp đồng như Bên A). Chưa có nơi nào lưu số thật nên để placeholder rõ ràng, chờ điền
     * qua application.yml/biến môi trường khi có thông tin chính thức. */
    private final String companyRepName;
    private final String companyRepTitle;
    private final String companyPhone;
    private final String companyTaxCode;
    private final String companyAddress;

    public ContractTemplateService(ContractTemplateRepository contractTemplateRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            ActivityRepository activityRepository,
            @Value("${company.legal-representative-name:[Chưa cấu hình]}") String companyRepName,
            @Value("${company.legal-representative-title:[Chưa cấu hình]}") String companyRepTitle,
            @Value("${company.phone:[Chưa cấu hình]}") String companyPhone,
            @Value("${company.tax-code:[Chưa cấu hình]}") String companyTaxCode,
            @Value("${company.address:[Chưa cấu hình]}") String companyAddress) {
        this.contractTemplateRepository = contractTemplateRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.activityRepository = activityRepository;
        this.companyRepName = companyRepName;
        this.companyRepTitle = companyRepTitle;
        this.companyPhone = companyPhone;
        this.companyTaxCode = companyTaxCode;
        this.companyAddress = companyAddress;
    }

    public ContractTemplate getActiveTemplateOrThrow() {
        return contractTemplateRepository.findFirstByStatusOrderByVersionDescCreatedAtDesc(ContractTemplateStatus.ACTIVE)
                .orElseThrow(() -> new AppException("BKG_TEMPLATE_NOT_ACTIVE",
                        "No ACTIVE contract template exists — seed data missing", HttpStatus.CONFLICT));
    }

    @Transactional(readOnly = true)
    public List<ContractTemplateResponse> listTemplates() {
        return contractTemplateRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ContractTemplateResponse activeTemplate() {
        return toResponse(getActiveTemplateOrThrow());
    }

    /**
     * Canonical HTML from {@link ContractTemplateSeeder} (Điều 12 synced with TOUR_CANCELLATION).
     * Does not touch DB — TM loads this into the editor then publishes a new version.
     */
    @Transactional(readOnly = true)
    public ContractTemplateResponse canonicalDraft() {
        return new ContractTemplateResponse(
                null,
                ContractTemplateSeeder.DEFAULT_TEMPLATE_NAME,
                0,
                null,
                ContractTemplateSeeder.DEFAULT_RICH_CONTENT,
                null,
                null);
    }

    /** Tour Manager publishes a new version; existing contracts retain their own snapshot. */
    @Transactional
    public ContractTemplateResponse publishTemplate(PublishContractTemplateRequest request) {
        String name = request.getName().trim();
        String content = request.getContent().trim();
        assertPlaceholdersKnown(content);

        contractTemplateRepository.findFirstByStatusOrderByVersionDescCreatedAtDesc(ContractTemplateStatus.ACTIVE)
                .ifPresent(active -> {
                    active.setStatus(ContractTemplateStatus.RETIRED);
                    contractTemplateRepository.save(active);
                });

        int nextVersion = contractTemplateRepository.findFirstByNameOrderByVersionDesc(name)
                .map(template -> template.getVersion() + 1)
                .orElse(1);
        ContractTemplate template = new ContractTemplate();
        template.setName(name);
        template.setVersion(nextVersion);
        template.setStatus(ContractTemplateStatus.ACTIVE);
        template.setContent(content);
        return toResponse(contractTemplateRepository.save(template));
    }

    public String renderHtml(String content, Map<String, String> variables) {
        return resolvePlaceholders(content, variables);
    }

    public Map<String, String> resolveVariables(BookingVersion version) {
        Booking booking = version.getBooking();
        Map<String, String> vars = new HashMap<>();

        if (booking.getSchoolRepresentativeProfileId() != null) {
            schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId())
                    .ifPresent(profile -> {
                        if (profile.getSchool() != null) {
                            vars.put("ten_truong", profile.getSchool().getName());
                        }
                        vars.put("nguoi_lien_he", profile.getFullName());
                        putIfNotNull(vars, "chuc_vu_a", profile.getPositionTitle());
                        putIfNotNull(vars, "dien_thoai_a", profile.getContactPhone());
                    });
        }

        vars.put("ten_cong_ty", COMPANY_NAME);
        vars.put("dai_dien_b", companyRepName);
        vars.put("chuc_vu_b", companyRepTitle);
        vars.put("dien_thoai_b", companyPhone);
        vars.put("mst_b", companyTaxCode);
        vars.put("dia_chi_b", companyAddress);

        putIfNotNull(vars, "khoi_lop", booking.getTargetGrade());
        vars.put("so_hoc_sinh", String.valueOf(version.getNumberOfStudents()));
        vars.put("so_giao_vien", String.valueOf(version.getNumberOfTeachers()));
        vars.put("so_phu_huynh", String.valueOf(version.getNumberOfParents()));
        if (booking.getDesiredTourDate() != null) {
            vars.put("ngay_tham_quan", booking.getDesiredTourDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }

        vars.put("don_gia", formatMoney(ProposalMoney.nz(version.getPricePerStudent())));
        vars.put("don_gia_gv", formatMoney(ProposalMoney.nz(version.getPricePerTeacher())));
        vars.put("don_gia_ph", formatMoney(ProposalMoney.nz(version.getPricePerParent())));
        vars.put("thanh_tien_hs", formatMoney(ProposalMoney.line(
                version.getNumberOfStudents(), version.getPricePerStudent())));
        vars.put("thanh_tien_gv", formatMoney(ProposalMoney.line(
                version.getNumberOfTeachers(), version.getPricePerTeacher())));
        vars.put("thanh_tien_ph", formatMoney(ProposalMoney.line(
                version.getNumberOfParents(), version.getPricePerParent())));
        vars.put("tong_gia_tri", formatMoney(version.expectedTotalAmount()));
        if (version.getDepositPercent() != null) {
            vars.put("phan_tram_coc", version.getDepositPercent().stripTrailingZeros().toPlainString());
        }
        if (version.getDepositAmount() != null) {
            vars.put("tien_coc", formatMoney(version.getDepositAmount()));
        }

        String activities = itinerarySummary(version);
        if (activities != null) {
            vars.put("danh_sach_hoat_dong", activities);
        }
        putIfNotNull(vars, "thong_tin_khac", version.getOtherInfo());
        vars.put("tom_tat_chinh_sach_huy",
                "Tóm tắt: ≥14 ngày hoàn gần như toàn bộ (trừ phí cố định); 7–13 ngày giữ 50% cọc; "
                        + "3–6 ngày giữ 100% cọc; dưới 3 ngày không hoàn. Lỗi Bên B / bất khả kháng: hoàn số đã thu trừ chi phí bắt buộc.");
        return vars;
    }

    private String itinerarySummary(BookingVersion version) {
        List<BookingItineraryItem> items = version.getItineraryItems() != null ? version.getItineraryItems() : List.of();
        if (items.isEmpty()) {
            return null;
        }
        Map<UUID, Activity> byId = activityRepository
                .findAllById(items.stream()
                        .map(BookingItineraryItem::getActivityId)
                        .filter(java.util.Objects::nonNull)
                        .toList())
                .stream().collect(Collectors.toMap(Activity::getId, a -> a));
        return items.stream()
                .sorted(Comparator.comparing(BookingItineraryItem::getStartDatetime,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(it -> {
                    Activity a = byId.get(it.getActivityId());
                    if (a == null) {
                        return null;
                    }
                    String name = it.getTitle() != null && !it.getTitle().isBlank() ? it.getTitle() : a.getName();
                    return a.getDestination() != null ? name + " (" + a.getDestination().getName() + ")" : name;
                })
                .filter(s -> s != null)
                .collect(Collectors.joining("; "));
    }

    public static String resolvePlaceholders(String text, Map<String, String> variables) {
        if (text == null) {
            return "";
        }
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String key = placeholderName(m.group(1));
            String value = key != null && variables != null ? variables.get(key) : null;
            m.appendReplacement(sb, Matcher.quoteReplacement(value != null && !value.isBlank() ? value : BLANK));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public void assertPlaceholdersKnown(String content) {
        Matcher matcher = PLACEHOLDER.matcher(content == null ? "" : content);
        while (matcher.find()) {
            String key = placeholderName(matcher.group(1));
            if (key == null) {
                continue;
            }
            if (!PLACEHOLDER_CATALOG.contains(key)) {
                throw new AppException("BKG_PLACEHOLDER_UNKNOWN",
                        "Unknown placeholder {{" + key + "}} in contract template",
                        HttpStatus.BAD_REQUEST);
            }
        }
    }

    /** TinyMCE hay bọc {{thanh_tien_gv}} bằng span — lấy đúng tên biến. */
    static String placeholderName(String inner) {
        if (inner == null) {
            return null;
        }
        String key = HTML_TAG.matcher(inner).replaceAll("")
                .replace("&nbsp;", "")
                .replace('\u00a0', ' ')
                .trim();
        return key.matches("[a-z_]+") ? key : null;
    }

    private ContractTemplateResponse toResponse(ContractTemplate template) {
        return new ContractTemplateResponse(template.getId(), template.getName(), template.getVersion(),
                template.getStatus(), template.getContent(), template.getCreatedAt(), template.getUpdatedAt());
    }

    private static void putIfNotNull(Map<String, String> vars, String key, String value) {
        if (value != null && !value.isBlank()) {
            vars.put(key, value);
        }
    }

    private static String formatMoney(BigDecimal amount) {
        return NumberFormat.getInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " VND";
    }
}

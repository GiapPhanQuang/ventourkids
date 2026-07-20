package com.ventourkids.features.booking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.ContractClauseSnapshot;
import com.ventourkids.features.booking.entity.ContractTemplate;
import com.ventourkids.features.booking.entity.ContractTemplateClause;
import com.ventourkids.features.booking.entity.ContractTemplateStatus;
import com.ventourkids.features.booking.entity.BookingVersionVehicle;
import com.ventourkids.features.booking.repository.BookingItineraryItemRepository;
import com.ventourkids.features.booking.repository.BookingVersionVehicleRepository;
import com.ventourkids.features.booking.repository.ContractTemplateClauseRepository;
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Template hợp đồng versioned + catalog placeholder (ADR-ALT-03). Chịu trách nhiệm:
 * chọn template ACTIVE, snapshot clause, resolve biến số từ booking/đề xuất, và render
 * văn bản thuần cho cột {@code contracts.content} (bản in được; bản Word có style do
 * {@link ContractExportService} đảm nhiệm).
 */
@Service
public class ContractTemplateService {

    /** Catalog placeholder cố định — template chứa key ngoài danh sách này bị từ chối (BR-ALT-08). */
    public static final Set<String> PLACEHOLDER_CATALOG = Set.of(
            "ten_truong", "nguoi_lien_he", "khoi_lop", "so_hoc_sinh", "so_hdv", "so_tracker",
            "so_xe", "loai_xe", "danh_sach_xe", "ngay_tham_quan", "don_gia", "tong_gia_tri", "phan_tram_coc",
            "tien_coc", "danh_sach_hoat_dong", "thong_tin_khac");

    /** Chỉ dùng trong khung "hai bên" cố định (renderPlainText/ContractExportService), KHÔNG thuộc
     * PLACEHOLDER_CATALOG vì không xuất hiện trong body clause soạn qua template. */
    static final String COMPANY_NAME = "CÔNG TY VENTOURKIDS";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-z_]+)}}");
    /** Chỗ trống điền tay trên bản in khi biến số chưa có giá trị. */
    private static final String BLANK = "................";

    private final ContractTemplateRepository contractTemplateRepository;
    private final ContractTemplateClauseRepository contractTemplateClauseRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final BookingItineraryItemRepository bookingItineraryItemRepository;
    private final BookingVersionVehicleRepository bookingVersionVehicleRepository;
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
            ContractTemplateClauseRepository contractTemplateClauseRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            BookingItineraryItemRepository bookingItineraryItemRepository,
            BookingVersionVehicleRepository bookingVersionVehicleRepository,
            ActivityRepository activityRepository,
            @Value("${company.legal-representative-name:[Chưa cấu hình]}") String companyRepName,
            @Value("${company.legal-representative-title:[Chưa cấu hình]}") String companyRepTitle,
            @Value("${company.phone:[Chưa cấu hình]}") String companyPhone,
            @Value("${company.tax-code:[Chưa cấu hình]}") String companyTaxCode,
            @Value("${company.address:[Chưa cấu hình]}") String companyAddress) {
        this.contractTemplateRepository = contractTemplateRepository;
        this.contractTemplateClauseRepository = contractTemplateClauseRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.bookingItineraryItemRepository = bookingItineraryItemRepository;
        this.bookingVersionVehicleRepository = bookingVersionVehicleRepository;
        this.activityRepository = activityRepository;
        this.companyRepName = companyRepName;
        this.companyRepTitle = companyRepTitle;
        this.companyPhone = companyPhone;
        this.companyTaxCode = companyTaxCode;
        this.companyAddress = companyAddress;
    }

    /** Template mặc định để sinh hợp đồng — bản ACTIVE mới nhất; không có → lỗi cấu hình. */
    public ContractTemplate getActiveTemplateOrThrow() {
        return contractTemplateRepository.findFirstByStatusOrderByVersionDescCreatedAtDesc(ContractTemplateStatus.ACTIVE)
                .orElseThrow(() -> new AppException("BKG_TEMPLATE_NOT_ACTIVE",
                        "No ACTIVE contract template exists — seed data missing", HttpStatus.CONFLICT));
    }

    public List<ContractTemplateClause> getClauses(UUID templateId) {
        return contractTemplateClauseRepository.findByTemplate_IdOrderBySortOrderAsc(templateId);
    }

    /** Snapshot clause của template vào hợp đồng (body giữ nguyên placeholder — nguồn diff). */
    public List<ContractClauseSnapshot> snapshotClauses(ContractTemplate template) {
        return getClauses(template.getId()).stream()
                .map(c -> new ContractClauseSnapshot(c.getSortOrder(), c.getHeading(), c.getBody(),
                        c.isEditable(), c.isRequired()))
                .toList();
    }

    /**
     * Resolve toàn bộ biến số theo catalog từ booking + đề xuất. Phải chạy trong transaction
     * (truy cập lazy version.getBooking() và profile.getSchool()).
     */
    public Map<String, String> resolveVariables(BookingVersion version) {
        Booking booking = version.getBooking();
        Map<String, String> vars = new HashMap<>();

        schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId())
                .ifPresent(profile -> {
                    if (profile.getSchool() != null) {
                        vars.put("ten_truong", profile.getSchool().getName());
                    }
                    vars.put("nguoi_lien_he", profile.getFullName());
                    putIfNotNull(vars, "chuc_vu_a", profile.getPositionTitle());
                    putIfNotNull(vars, "dien_thoai_a", profile.getContactPhone());
                });

        vars.put("ten_cong_ty", COMPANY_NAME);
        vars.put("dai_dien_b", companyRepName);
        vars.put("chuc_vu_b", companyRepTitle);
        vars.put("dien_thoai_b", companyPhone);
        vars.put("mst_b", companyTaxCode);
        vars.put("dia_chi_b", companyAddress);

        putIfNotNull(vars, "khoi_lop", booking.getTargetGrade());
        vars.put("so_hoc_sinh", String.valueOf(version.getNumberOfStudents()));
        vars.put("so_hdv", String.valueOf(version.getNumberOfTourGuides()));
        vars.put("so_tracker", String.valueOf(version.getNumberOfTrackers()));
        vars.put("so_xe", String.valueOf(version.getNumberOfVehicles()));
        putIfNotNull(vars, "loai_xe", version.getVehicleType());
        putIfNotNull(vars, "danh_sach_xe", vehicleSummary(version.getId()));
        if (booking.getDesiredTourDate() != null) {
            vars.put("ngay_tham_quan", booking.getDesiredTourDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }

        BigDecimal price = version.getPricePerStudent() != null ? version.getPricePerStudent() : BigDecimal.ZERO;
        vars.put("don_gia", formatMoney(price));
        vars.put("tong_gia_tri", formatMoney(price.multiply(BigDecimal.valueOf(version.getNumberOfStudents()))));
        if (version.getDepositPercent() != null) {
            vars.put("phan_tram_coc", version.getDepositPercent().stripTrailingZeros().toPlainString());
        }
        if (version.getDepositAmount() != null) {
            vars.put("tien_coc", formatMoney(version.getDepositAmount()));
        }

        String activities = itinerarySummary(version.getId());
        if (activities != null) {
            vars.put("danh_sach_hoat_dong", activities);
        }
        putIfNotNull(vars, "thong_tin_khac", version.getOtherInfo());
        return vars;
    }

    /** "2 xe 45 chỗ; 1 xe 16 chỗ (dành cho giáo viên)" — theo thứ tự sale nhập. */
    private String vehicleSummary(UUID versionId) {
        List<BookingVersionVehicle> vehicles =
                bookingVersionVehicleRepository.findByBookingVersion_IdOrderBySortOrderAsc(versionId);
        if (vehicles.isEmpty()) {
            return null;
        }
        return vehicles.stream()
                .map(v -> v.getQuantity() + " " + v.getVehicleType()
                        + (v.getNote() != null && !v.getNote().isBlank() ? " (" + v.getNote() + ")" : ""))
                .collect(Collectors.joining("; "));
    }

    /** "Tham quan bảo tàng (Lăng Bác); Trải nghiệm làm gốm (Bát Tràng)" — theo thứ tự thời gian. */
    private String itinerarySummary(UUID versionId) {
        List<BookingItineraryItem> items =
                bookingItineraryItemRepository.findByBookingVersion_IdOrderByStartDatetimeAsc(versionId);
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
                .map(it -> {
                    Activity a = byId.get(it.getActivityId());
                    if (a == null) {
                        return null;
                    }
                    // Ưu tiên title đã lưu trên BookingItineraryItem (đóng băng lúc gửi đề xuất) thay vì
                    // tên Activity SỐNG — hợp đồng chỉ resolve 1 lần lúc tạo draft rồi đông cứng vào
                    // contract.variables (snapshot), nhưng nếu đọc tên sống ở ĐÚNG LÚC RESOLVE mà Activity
                    // vừa bị đổi tên sau khi trường đã chấp nhận đề xuất, hợp đồng sẽ ghi sai với thứ đã
                    // thoả thuận. title luôn có do CreateProposalPage tự điền = tên Activity lúc thêm vào
                    // đề xuất (BookingVersionServiceImpl fallback tên Activity sống chỉ còn cho item cũ
                    // trước khi field này tồn tại).
                    String name = it.getTitle() != null && !it.getTitle().isBlank() ? it.getTitle() : a.getName();
                    return a.getDestination() != null ? name + " (" + a.getDestination().getName() + ")" : name;
                })
                .filter(s -> s != null)
                .collect(Collectors.joining("; "));
    }

    /** Thay {{key}} bằng giá trị; key thiếu giá trị → chỗ trống điền tay (không ném lỗi). */
    public static String resolvePlaceholders(String text, Map<String, String> variables) {
        if (text == null) {
            return "";
        }
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String value = variables != null ? variables.get(m.group(1)) : null;
            m.appendReplacement(sb, Matcher.quoteReplacement(value != null && !value.isBlank() ? value : BLANK));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Validate mọi placeholder trong danh sách clause thuộc catalog (dùng khi lưu template — Phase 2 UI). */
    public void assertPlaceholdersKnown(List<ContractTemplateClause> clauses) {
        for (ContractTemplateClause clause : clauses) {
            Matcher m = PLACEHOLDER.matcher(clause.getBody());
            while (m.find()) {
                if (!PLACEHOLDER_CATALOG.contains(m.group(1))) {
                    throw new AppException("BKG_PLACEHOLDER_UNKNOWN",
                            "Unknown placeholder {{" + m.group(1) + "}} in clause \"" + clause.getHeading() + "\"",
                            HttpStatus.BAD_REQUEST);
                }
            }
        }
    }

    /**
     * Văn bản hợp đồng thuần (cột contracts.content): khung cố định (quốc hiệu, hai bên, chữ ký)
     * + các điều khoản đã đánh số, placeholder đã resolve. Bản in tay/preview; bản Word có style
     * do ContractExportService render từ cùng dữ liệu.
     */
    public String renderPlainText(List<ContractClauseSnapshot> clauses, Map<String, String> variables) {
        StringBuilder sb = new StringBuilder();
        sb.append("""
                CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM
                Độc lập - Tự do - Hạnh phúc
                --------------------

                HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN
                Số: ......../HĐDV-VTK

                BÊN A (BÊN SỬ DỤNG DỊCH VỤ) - NHÀ TRƯỜNG
                - Đơn vị: %s
                - Đại diện: %s
                - Chức vụ: %s
                - Điện thoại: %s

                BÊN B (BÊN CUNG CẤP DỊCH VỤ)
                - Đơn vị: %s
                - Đại diện: %s
                - Chức vụ: %s
                - Điện thoại: %s
                - Mã số thuế: %s
                - Địa chỉ: %s

                Hai bên thống nhất ký kết hợp đồng với các điều khoản sau:
                """.formatted(
                variables.getOrDefault("ten_truong", BLANK),
                variables.getOrDefault("nguoi_lien_he", BLANK),
                variables.getOrDefault("chuc_vu_a", BLANK),
                variables.getOrDefault("dien_thoai_a", BLANK),
                variables.getOrDefault("ten_cong_ty", COMPANY_NAME),
                variables.getOrDefault("dai_dien_b", BLANK),
                variables.getOrDefault("chuc_vu_b", BLANK),
                variables.getOrDefault("dien_thoai_b", BLANK),
                variables.getOrDefault("mst_b", BLANK),
                variables.getOrDefault("dia_chi_b", BLANK)));

        int index = 1;
        for (ContractClauseSnapshot clause : clauses) {
            sb.append('\n').append("ĐIỀU ").append(index++).append(". ").append(clause.getHeading()).append('\n');
            sb.append(resolvePlaceholders(clause.getBody(), variables)).append('\n');
        }

        sb.append("""

                        ĐẠI DIỆN BÊN A                                  ĐẠI DIỆN BÊN B
                     (Ký, ghi rõ họ tên)                            (Ký, ghi rõ họ tên)
                """);
        return sb.toString();
    }

    private static void putIfNotNull(Map<String, String> vars, String key, String value) {
        if (value != null && !value.isBlank()) {
            vars.put(key, value);
        }
    }

    static String formatMoney(BigDecimal value) {
        return NumberFormat.getInstance(new Locale("vi", "VN")).format(value);
    }
}

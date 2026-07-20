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
import com.ventourkids.features.booking.repository.ContractTemplateRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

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
            "ten_truong", "nguoi_lien_he", "khoi_lop", "so_hoc_sinh", "so_hdv", "so_tracker",
            "so_xe", "loai_xe", "danh_sach_xe", "ngay_tham_quan", "don_gia", "tong_gia_tri", "phan_tram_coc",
            "tien_coc", "danh_sach_hoat_dong", "thong_tin_khac");

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-z_]+)}}");
    private static final String BLANK = "................";

    private final ContractTemplateRepository contractTemplateRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final ActivityRepository activityRepository;

    public ContractTemplateService(ContractTemplateRepository contractTemplateRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            ActivityRepository activityRepository) {
        this.contractTemplateRepository = contractTemplateRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.activityRepository = activityRepository;
    }

    public ContractTemplate getActiveTemplateOrThrow() {
        return contractTemplateRepository.findFirstByStatusOrderByVersionDescCreatedAtDesc(ContractTemplateStatus.ACTIVE)
                .orElseThrow(() -> new AppException("BKG_TEMPLATE_NOT_ACTIVE",
                        "No ACTIVE contract template exists — seed data missing", HttpStatus.CONFLICT));
    }

    public List<ContractTemplateClause> getClauses(UUID templateId) {
        ContractTemplate template = contractTemplateRepository.findById(templateId)
                .orElseThrow(() -> new AppException("BKG_TEMPLATE_NOT_FOUND", "Template not found", HttpStatus.NOT_FOUND));
        return template.getClauses() != null ? template.getClauses() : List.of();
    }

    public List<ContractClauseSnapshot> snapshotClauses(ContractTemplate template) {
        List<ContractTemplateClause> clauses = template.getClauses() != null ? template.getClauses() : List.of();
        return clauses.stream()
                .sorted(Comparator.comparingInt(ContractTemplateClause::getSortOrder))
                .map(c -> new ContractClauseSnapshot(c.getSortOrder(), c.getHeading(), c.getBody(),
                        c.isEditable(), c.isRequired()))
                .toList();
    }

    public Map<String, String> resolveVariables(BookingVersion version) {
        Booking booking = version.getBooking();
        Map<String, String> vars = new HashMap<>();

        schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId())
                .ifPresent(profile -> {
                    if (profile.getSchool() != null) {
                        vars.put("ten_truong", profile.getSchool().getName());
                    }
                    vars.put("nguoi_lien_he", profile.getFullName());
                });

        putIfNotNull(vars, "khoi_lop", booking.getTargetGrade());
        vars.put("so_hoc_sinh", String.valueOf(version.getNumberOfStudents()));
        vars.put("so_hdv", String.valueOf(version.getNumberOfTourGuides()));
        vars.put("so_tracker", String.valueOf(version.getNumberOfTrackers()));
        vars.put("so_xe", String.valueOf(version.getNumberOfVehicles()));
        putIfNotNull(vars, "loai_xe", version.getVehicleType());
        putIfNotNull(vars, "danh_sach_xe", vehicleSummary(version));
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

        String activities = itinerarySummary(version);
        if (activities != null) {
            vars.put("danh_sach_hoat_dong", activities);
        }
        putIfNotNull(vars, "thong_tin_khac", version.getOtherInfo());
        return vars;
    }

    private String vehicleSummary(BookingVersion version) {
        List<BookingVersionVehicle> vehicles = version.getVehicles() != null ? version.getVehicles() : List.of();
        if (vehicles.isEmpty()) {
            return null;
        }
        return vehicles.stream()
                .sorted(Comparator.comparingInt(BookingVersionVehicle::getSortOrder))
                .map(v -> v.getQuantity() + " " + v.getVehicleType()
                        + (v.getNote() != null && !v.getNote().isBlank() ? " (" + v.getNote() + ")" : ""))
                .collect(Collectors.joining("; "));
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
                    return a.getDestination() != null ? a.getName() + " (" + a.getDestination().getName() + ")" : a.getName();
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
            String value = variables != null ? variables.get(m.group(1)) : null;
            m.appendReplacement(sb, Matcher.quoteReplacement(value != null && !value.isBlank() ? value : BLANK));
        }
        m.appendTail(sb);
        return sb.toString();
    }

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

    public String renderPlainText(List<ContractClauseSnapshot> clauses, Map<String, String> variables) {
        StringBuilder sb = new StringBuilder();
        sb.append("""
                CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM
                Độc lập - Tự do - Hạnh phúc
                --------------------

                HỢP ĐỒNG DỊCH VỤ TỔ CHỨC CHUYẾN THAM QUAN
                Số: ......../HĐDV-VTK

                """);
        int i = 1;
        for (ContractClauseSnapshot clause : clauses) {
            sb.append("Điều ").append(i++).append(". ").append(clause.getHeading()).append('\n');
            sb.append(resolvePlaceholders(clause.getBody(), variables)).append("\n\n");
        }
        return sb.toString();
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

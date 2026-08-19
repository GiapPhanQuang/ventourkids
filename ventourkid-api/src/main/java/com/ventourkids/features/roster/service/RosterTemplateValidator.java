package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates the roster template header row and maps aliases to canonical fields.
 */
@Component
public class RosterTemplateValidator {
    private static final Map<String, String> HEADER_ALIASES = Map.ofEntries(
            Map.entry("fullname", "fullName"),
            Map.entry("studentname", "fullName"),
            Map.entry("hoten", "fullName"),
            Map.entry("hovatenhs", "fullName"),
            Map.entry("name", "fullName"),
            Map.entry("studentcode", "studentCode"),
            Map.entry("studentinternalcode", "studentCode"),
            Map.entry("code", "studentCode"),
            Map.entry("mahs", "studentCode"),
            Map.entry("mahocsinh", "studentCode"),
            Map.entry("identitynumber", "identityNumber"),
            Map.entry("identity", "identityNumber"),
            Map.entry("madinhdanh", "identityNumber"),
            Map.entry("cccd", "identityNumber"),
            Map.entry("cmnd", "identityNumber"),
            Map.entry("cancuoc", "identityNumber"),
            Map.entry("dob", "dateOfBirth"),
            Map.entry("dateofbirth", "dateOfBirth"),
            Map.entry("ngaysinh", "dateOfBirth"),
            Map.entry("gender", "gender"),
            Map.entry("gioitinh", "gender"),
            Map.entry("parentname", "parentName"),
            Map.entry("tenphuhuynh", "parentName"),
            Map.entry("parentphone", "parentPhone"),
            Map.entry("phone", "parentPhone"),
            Map.entry("sdtphuhuynh", "parentPhone"),
            Map.entry("sodienthoaiphuhuynh", "parentPhone"),
            Map.entry("parentemail", "parentEmail"),
            Map.entry("emailphuhuynh", "parentEmail"),
            Map.entry("emaillienhe", "parentEmail"),
            Map.entry("contactemail", "parentEmail"),
            Map.entry("email", "parentEmail"),
            Map.entry("class", "className"),
            Map.entry("classname", "className"),
            Map.entry("lop", "className"),
            Map.entry("notes", "notes"),
            Map.entry("note", "notes"),
            Map.entry("ghichu", "notes"),
            Map.entry("luuydacbiet", "notes"),
            Map.entry("foodallergy", "foodAllergies"),
            Map.entry("foodallergies", "foodAllergies"),
            Map.entry("diungthucpham", "foodAllergies"),
            Map.entry("allergy", "foodAllergies"),
            Map.entry("allergies", "foodAllergies"),
            Map.entry("medicalseverity", "medicalSeverity"),
            Map.entry("severity", "medicalSeverity"),
            Map.entry("mucdonguyhiem", "medicalSeverity"),
            Map.entry("dietaryrestrictions", "dietaryRestrictions"),
            Map.entry("diet", "dietaryRestrictions"),
            Map.entry("chedodinhduong", "dietaryRestrictions"),
            Map.entry("xe", "vehicleLabel"),
            Map.entry("suxe", "vehicleLabel"),
            Map.entry("soxe", "vehicleLabel"),
            Map.entry("soxecuaxe", "vehicleLabel"),
            Map.entry("vehicle", "vehicleLabel"),
            Map.entry("bus", "vehicleLabel"),
            Map.entry("vehiclelabel", "vehicleLabel"),
            Map.entry("xesohieu", "vehicleLabel"),
            Map.entry("loaixe", "vehicleType"),
            Map.entry("loaix", "vehicleType"),
            Map.entry("loaiphuongtien", "vehicleType"),
            Map.entry("vehicletype", "vehicleType"),
            Map.entry("phuongtien", "vehicleType")
    );
    private static final List<String> REQUIRED_HEADERS = List.of(
            "fullName",
            "dateOfBirth",
            "className",
            "parentPhone",
            "parentEmail",
            "identityNumber");
    private static final Set<String> REQUIRED = new LinkedHashSet<>(REQUIRED_HEADERS);

    /**
     * Converts raw headers into a column index to canonical field map.
     *
     * @param headers raw header values
     * @return column index to field map
     */
    public Map<Integer, String> validateAndMap(List<String> headers) {
        if (headers == null || headers.isEmpty() || headers.stream().allMatch(String::isBlank)) {
            throw mismatch("Tiêu đề của file danh sách học sinh bị trống");
        }
        Map<Integer, String> mapped = new java.util.HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String canonical = HEADER_ALIASES.get(normalizeHeader(headers.get(i)));
            if (canonical != null) {
                mapped.put(i, canonical);
            }
        }
        Set<String> present = mapped.values().stream().collect(Collectors.toSet());
        if (!present.containsAll(REQUIRED)) {
            List<String> missingHeaders = new ArrayList<>();
            for (String requiredHeader : REQUIRED_HEADERS) {
                if (!present.contains(requiredHeader)) {
                    missingHeaders.add(requiredHeader);
                }
            }
            throw mismatch("File danh sách học sinh thiếu các cột bắt buộc: " + String.join(", ", missingHeaders),
                    missingHeaders);
        }
        return mapped;
    }

    /** Maps known aliases without enforcing required student columns (class→bus sheets). */
    public Map<Integer, String> mapKnownHeaders(List<String> headers) {
        Map<Integer, String> mapped = new java.util.HashMap<>();
        if (headers == null) {
            return mapped;
        }
        for (int i = 0; i < headers.size(); i++) {
            String canonical = HEADER_ALIASES.get(normalizeHeader(headers.get(i)));
            if (canonical != null) {
                mapped.put(i, canonical);
            }
        }
        return mapped;
    }

    private String normalizeHeader(String header) {
        if (header == null) {
            return "";
        }
        // "đ"/"Đ" không phải ký tự tổ hợp (base + dấu) nên Normalizer.Form.NFD không tách được —
        // phải tự thay trước, nếu không "SĐT"/"định danh" sẽ mất chữ D khi strip \p{M} (xem
        // AccompanyingTemplateValidator.normalizeHeader, đã có fix này từ trước).
        String withAsciiD = header.trim()
                .replace('đ', 'd')
                .replace('Đ', 'D');
        String normalized = Normalizer.normalize(withAsciiD, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]", "");
        return normalized.toLowerCase(Locale.ROOT);
    }

    private RosterTemplateException mismatch(String message) {
        return mismatch(message, List.of());
    }

    private RosterTemplateException mismatch(String message, List<String> missingHeaders) {
        return new RosterTemplateException(RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name(), message,
                HttpStatus.BAD_REQUEST, missingHeaders);
    }
}

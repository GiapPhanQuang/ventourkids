package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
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
 * Validates accompanying-adult sheet headers and maps aliases to canonical fields.
 */
@Component
public class AccompanyingTemplateValidator {
    private static final Map<String, String> HEADER_ALIASES = Map.ofEntries(
            Map.entry("fullname", "fullName"),
            Map.entry("hoten", "fullName"),
            Map.entry("name", "fullName"),
            Map.entry("adultname", "fullName"),
            Map.entry("tennguoilon", "fullName"),
            Map.entry("participantrole", "participantRole"),
            Map.entry("role", "participantRole"),
            Map.entry("vaitro", "participantRole"),
            Map.entry("loai", "participantRole"),
            Map.entry("phone", "phone"),
            Map.entry("sodienthoai", "phone"),
            Map.entry("sdt", "phone"),
            Map.entry("dienthoai", "phone"),
            Map.entry("email", "email"),
            Map.entry("emaillienhe", "email"),
            Map.entry("emailnguoidikem", "email"),
            Map.entry("emailphuhuynh", "email"),
            Map.entry("contactemail", "email"),
            Map.entry("assignedclassname", "assignedClassName"),
            Map.entry("classname", "assignedClassName"),
            Map.entry("class", "assignedClassName"),
            Map.entry("lop", "assignedClassName"),
            Map.entry("lopphutrach", "assignedClassName"),
            Map.entry("xe", "vehicleLabel"),
            Map.entry("suxe", "vehicleLabel"),
            Map.entry("vehicle", "vehicleLabel"),
            Map.entry("bus", "vehicleLabel"),
            Map.entry("vehiclelabel", "vehicleLabel")
    );
    private static final List<String> REQUIRED_HEADERS = List.of("fullName", "participantRole", "phone");
    private static final Set<String> REQUIRED = new LinkedHashSet<>(REQUIRED_HEADERS);

    public boolean looksLikeAccompanyingHeaders(List<String> headers) {
        if (headers == null || headers.isEmpty()) {
            return false;
        }
        Set<String> present = new LinkedHashSet<>();
        for (String header : headers) {
            String canonical = HEADER_ALIASES.get(normalizeHeader(header));
            if (canonical != null) {
                present.add(canonical);
            }
        }
        return present.contains("participantRole") && present.contains("fullName");
    }

    public Map<Integer, String> validateAndMap(List<String> headers) {
        if (headers == null || headers.isEmpty() || headers.stream().allMatch(String::isBlank)) {
            throw mismatch("Tiêu đề của file danh sách người đi kèm bị trống");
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
            throw mismatch("File danh sách người đi kèm thiếu các cột bắt buộc: " + String.join(", ", missingHeaders),
                    missingHeaders);
        }
        return mapped;
    }

    public AccompanyingParticipantRole parseRole(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = normalizeHeader(raw);
        return switch (normalized) {
            case "teacher", "giaovien", "gv", "gvtruong" -> AccompanyingParticipantRole.TEACHER;
            case "gvcn", "homeroomteacher", "giaovienchunhiem" -> AccompanyingParticipantRole.HOMEROOM_TEACHER;
            case "accompanyingparent", "parent", "phuhuynh", "phuhuynhdicung", "phdicung", "ph" ->
                    AccompanyingParticipantRole.ACCOMPANYING_PARENT;
            case "tourguide", "guide", "hdv", "huongdanvien" -> AccompanyingParticipantRole.TOUR_GUIDE;
            case "medicalstaff", "medical", "yte", "bacsi", "yta" -> AccompanyingParticipantRole.MEDICAL_STAFF;
            default -> {
                try {
                    yield AccompanyingParticipantRole.valueOf(raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_'));
                } catch (IllegalArgumentException ignored) {
                    yield null;
                }
            }
        };
    }

    private String normalizeHeader(String header) {
        if (header == null) {
            return "";
        }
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

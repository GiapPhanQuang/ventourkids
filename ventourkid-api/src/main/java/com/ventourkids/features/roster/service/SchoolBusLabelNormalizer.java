package com.ventourkids.features.roster.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Canonicalizes school bus labels from roster files (e.g. {@code Xe Số 01: Lớp 1B+1C} → {@code XE_SO_01}).
 */
public final class SchoolBusLabelNormalizer {

    // Chấp nhận cả "Xe Số 01" (mẫu đầy đủ) lẫn cách ghi gọn thường gặp trong Excel: "Xe 01" / "xe01".
    private static final Pattern XE_SO = Pattern.compile("xe\\s*(?:so\\s*)?0*(\\d+)", Pattern.CASE_INSENSITIVE);

    private SchoolBusLabelNormalizer() {
    }

    /**
     * @return canonical key like {@code XE_SO_01}, or null if blank/unrecognized
     */
    public static String canonicalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = stripAccents(raw.trim()).toLowerCase(Locale.ROOT);
        Matcher matcher = XE_SO.matcher(normalized);
        if (!matcher.find()) {
            return null;
        }
        int number = Integer.parseInt(matcher.group(1));
        return String.format(Locale.ROOT, "XE_SO_%02d", number);
    }

    /** Human-readable label stored on {@code operation_vehicles.external_label}. */
    public static String displayLabel(String canonical) {
        if (canonical == null || canonical.isBlank()) {
            return null;
        }
        Matcher matcher = Pattern.compile("XE_SO_0*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(canonical.trim());
        if (!matcher.matches()) {
            return canonical.trim();
        }
        int number = Integer.parseInt(matcher.group(1));
        return String.format(Locale.ROOT, "Xe số %02d", number);
    }

    public static String displayFromRaw(String raw) {
        String canonical = canonicalize(raw);
        return canonical == null ? null : displayLabel(canonical);
    }

    private static String stripAccents(String value) {
        String withAsciiD = value.replace('đ', 'd').replace('Đ', 'D');
        return Normalizer.normalize(withAsciiD, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}

package com.ventourkids.features.identity.service;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.repository.SchoolRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Detects likely-duplicate schools when Sales / self-registration creates a new school.
 * Hard matches must block create; soft matches are advisory for UI.
 */
@Service
public class SchoolDedupeService {

    public static final String STRENGTH_HARD = "HARD";
    public static final String STRENGTH_SOFT = "SOFT";

    /** ~80–90 m at equator; used as a coarse bounding box before haversine. */
    private static final double NEAR_DEG = 0.0008;
    private static final double HARD_DISTANCE_METERS = 90.0;

    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9\\s]");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final Set<String> NAME_STOPWORDS = Set.of(
            "truong", "thcs", "thpt", "tieu", "hoc", "mam", "non", "pho", "thong",
            "trung", "cap", "co", "so", "dai", "th", "pt");

    /** School education level inferred from the raw name (before stopword stripping). */
    enum SchoolLevel {
        PRESCHOOL,
        PRIMARY,
        LOWER_SECONDARY,
        UPPER_SECONDARY,
        UNKNOWN
    }

    private final SchoolRepository schoolRepository;

    public SchoolDedupeService(SchoolRepository schoolRepository) {
        this.schoolRepository = schoolRepository;
    }

    public record SchoolCandidate(
            String name,
            String addressLine,
            String phone,
            Double latitude,
            Double longitude) {
    }

    public record SchoolDuplicateMatch(
            UUID schoolId,
            String name,
            String addressLine,
            String phone,
            String email,
            Double latitude,
            Double longitude,
            String matchStrength,
            String reason) {
    }

    public record SchoolDuplicateDetails(
            SchoolDuplicateMatch existingSchool,
            List<SchoolDuplicateMatch> matches) {
    }

    /** All ranked matches (hard first). Empty if no likely duplicate. */
    public List<SchoolDuplicateMatch> findMatches(SchoolCandidate candidate) {
        if (candidate == null || !StringUtils.hasText(candidate.name())) {
            return List.of();
        }

        Map<UUID, SchoolDuplicateMatch> byId = new LinkedHashMap<>();
        for (School school : loadCandidates(candidate)) {
            evaluate(candidate, school).ifPresent(match -> byId.putIfAbsent(match.schoolId(), match));
        }

        List<SchoolDuplicateMatch> matches = new ArrayList<>(byId.values());
        matches.sort(Comparator
                .comparing((SchoolDuplicateMatch m) -> STRENGTH_HARD.equals(m.matchStrength()) ? 0 : 1)
                .thenComparing(SchoolDuplicateMatch::name, String.CASE_INSENSITIVE_ORDER));
        return matches;
    }

    public Optional<SchoolDuplicateMatch> findHardMatch(SchoolCandidate candidate) {
        return findMatches(candidate).stream()
                .filter(m -> STRENGTH_HARD.equals(m.matchStrength()))
                .findFirst();
    }

    public SchoolDuplicateDetails toDetails(SchoolDuplicateMatch hard, List<SchoolDuplicateMatch> all) {
        return new SchoolDuplicateDetails(hard, all == null ? List.of(hard) : all);
    }

    private List<School> loadCandidates(SchoolCandidate candidate) {
        Map<UUID, School> byId = new LinkedHashMap<>();

        String nameKey = normalizeName(candidate.name());
        if (StringUtils.hasText(nameKey)) {
            String token = nameKey.length() <= 4 ? nameKey : nameKey.substring(0, Math.min(12, nameKey.length()));
            for (School school : schoolRepository.findTop20ByNameUnaccent("%" + token + "%")) {
                byId.putIfAbsent(school.getId(), school);
            }
            // Also try raw lower keyword for DB unaccent LIKE
            String raw = fold(candidate.name());
            if (StringUtils.hasText(raw)) {
                String rawToken = raw.length() <= 4 ? raw : raw.substring(0, Math.min(16, raw.length()));
                for (School school : schoolRepository.findTop20ByNameUnaccent("%" + rawToken + "%")) {
                    byId.putIfAbsent(school.getId(), school);
                }
            }
        }

        String digits = phoneDigits(candidate.phone());
        if (digits.length() >= 9) {
            String suffix = digits.substring(digits.length() - 9);
            for (School school : schoolRepository.findTop20ByPhoneDigitsContaining(suffix)) {
                byId.putIfAbsent(school.getId(), school);
            }
        }

        if (candidate.latitude() != null && candidate.longitude() != null) {
            double lat = candidate.latitude();
            double lng = candidate.longitude();
            for (School school : schoolRepository.findNear(lat - NEAR_DEG, lat + NEAR_DEG, lng - NEAR_DEG, lng + NEAR_DEG)) {
                byId.putIfAbsent(school.getId(), school);
            }
        }

        return List.copyOf(byId.values());
    }

    private Optional<SchoolDuplicateMatch> evaluate(SchoolCandidate candidate, School existing) {
        String candName = normalizeName(candidate.name());
        String existName = normalizeName(existing.getName());
        String candPhone = phoneDigits(candidate.phone());
        String existPhone = phoneDigits(existing.getPhone());
        String candAddr = normalizeAddress(candidate.addressLine());
        String existAddr = normalizeAddress(existing.getAddressLine());
        boolean levelConflict = levelsConflict(detectLevel(candidate.name()), detectLevel(existing.getName()));

        // Same school phone is always HARD — level wording in the name does not matter.
        if (candPhone.length() >= 9 && existPhone.length() >= 9
                && candPhone.substring(candPhone.length() - 9).equals(existPhone.substring(existPhone.length() - 9))) {
            return Optional.of(toMatch(existing, STRENGTH_HARD, "Trùng số điện thoại trường"));
        }

        // Core name equal after stripping "THCS"/"Tiểu học"/… — HARD only when levels are compatible.
        // "Tiểu học Ứng Hòe" vs "THCS Ứng Hòe" share core "ung hoe" but are different schools → SOFT.
        if (StringUtils.hasText(candName) && candName.equals(existName)) {
            if (levelConflict) {
                return Optional.of(toMatch(existing, STRENGTH_SOFT,
                        "Cùng địa danh nhưng khác cấp học — kiểm tra trước khi tạo mới"));
            }
            return Optional.of(toMatch(existing, STRENGTH_HARD, "Trùng tên trường"));
        }

        double nameScore = tokenJaccard(candName, existName);
        boolean addressSimilar = addressesSimilar(candAddr, existAddr);

        if (nameScore >= 0.72 && addressSimilar) {
            if (levelConflict) {
                return Optional.of(toMatch(existing, STRENGTH_SOFT,
                        "Tên/địa chỉ gần giống nhưng khác cấp học — kiểm tra trước khi tạo mới"));
            }
            return Optional.of(toMatch(existing, STRENGTH_HARD, "Tên và địa chỉ gần giống"));
        }

        if (candidate.latitude() != null && candidate.longitude() != null
                && existing.getLatitude() != null && existing.getLongitude() != null) {
            double meters = haversineMeters(
                    candidate.latitude(), candidate.longitude(),
                    existing.getLatitude(), existing.getLongitude());
            if (meters <= HARD_DISTANCE_METERS && nameScore >= 0.45) {
                if (levelConflict) {
                    return Optional.of(toMatch(existing, STRENGTH_SOFT,
                            String.format(Locale.ROOT,
                                    "Gần vị trí bản đồ (%.0fm) nhưng khác cấp học — kiểm tra trước khi tạo mới",
                                    meters)));
                }
                return Optional.of(toMatch(existing, STRENGTH_HARD,
                        String.format(Locale.ROOT, "Cùng vị trí bản đồ (%.0fm) và tên gần giống", meters)));
            }
        }

        if (nameScore >= 0.5 || (nameScore >= 0.4 && addressSimilar) || levelConflict && nameScore >= 0.35) {
            return Optional.of(toMatch(existing, STRENGTH_SOFT, "Có thể trùng — kiểm tra trước khi tạo mới"));
        }

        return Optional.empty();
    }

    private static SchoolDuplicateMatch toMatch(School school, String strength, String reason) {
        return new SchoolDuplicateMatch(
                school.getId(),
                school.getName(),
                school.getAddressLine(),
                school.getPhone(),
                school.getEmail(),
                school.getLatitude(),
                school.getLongitude(),
                strength,
                reason);
    }

    static String normalizeName(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String folded = fold(value);
        folded = NON_ALNUM.matcher(folded).replaceAll(" ");
        folded = MULTI_SPACE.matcher(folded).replaceAll(" ").trim();
        if (folded.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String token : folded.split(" ")) {
            if (token.isBlank() || NAME_STOPWORDS.contains(token)) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(token);
        }
        return sb.toString();
    }

    /**
     * Detects school level from the original name so "Tiểu học X" and "THCS X" are not treated
     * as the same school after stopword stripping.
     */
    static SchoolLevel detectLevel(String value) {
        if (!StringUtils.hasText(value)) {
            return SchoolLevel.UNKNOWN;
        }
        String folded = fold(value);
        folded = NON_ALNUM.matcher(folded).replaceAll(" ");
        folded = MULTI_SPACE.matcher(folded).replaceAll(" ").trim();
        if (folded.isEmpty()) {
            return SchoolLevel.UNKNOWN;
        }
        String padded = " " + folded + " ";

        if (padded.contains(" mam non ") || padded.contains(" mau giao ") || padded.contains(" nha tre ")) {
            return SchoolLevel.PRESCHOOL;
        }
        if (padded.contains(" tieu hoc ") || padded.contains(" cap 1 ") || padded.contains(" cap i ")) {
            return SchoolLevel.PRIMARY;
        }
        if (padded.contains(" thcs ")
                || padded.contains(" trung hoc co so ")
                || padded.contains(" cap 2 ")
                || padded.contains(" cap ii ")) {
            return SchoolLevel.LOWER_SECONDARY;
        }
        if (padded.contains(" thpt ")
                || padded.contains(" trung hoc pho thong ")
                || padded.contains(" cap 3 ")
                || padded.contains(" cap iii ")) {
            return SchoolLevel.UPPER_SECONDARY;
        }
        return SchoolLevel.UNKNOWN;
    }

    static boolean levelsConflict(SchoolLevel left, SchoolLevel right) {
        return left != SchoolLevel.UNKNOWN
                && right != SchoolLevel.UNKNOWN
                && left != right;
    }

    static String normalizeAddress(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String folded = fold(value);
        folded = NON_ALNUM.matcher(folded).replaceAll(" ");
        return MULTI_SPACE.matcher(folded).replaceAll(" ").trim();
    }

    static String phoneDigits(String phone) {
        if (!StringUtils.hasText(phone)) {
            return "";
        }
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.startsWith("840") && digits.length() >= 11) {
            digits = "84" + digits.substring(3);
        } else if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.startsWith("0") && digits.length() >= 9 && digits.length() <= 11) {
            digits = "84" + digits.substring(1);
        }
        return digits;
    }

    static String fold(String value) {
        String nfd = Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        String withoutMarks = nfd.replaceAll("\\p{M}+", "");
        return withoutMarks.replace('đ', 'd');
    }

    static boolean addressesSimilar(String a, String b) {
        if (!StringUtils.hasText(a) || !StringUtils.hasText(b)) {
            return false;
        }
        if (a.equals(b) || a.contains(b) || b.contains(a)) {
            return true;
        }
        return tokenJaccard(a, b) >= 0.55;
    }

    static double tokenJaccard(String a, String b) {
        if (!StringUtils.hasText(a) || !StringUtils.hasText(b)) {
            return 0;
        }
        Set<String> left = tokens(a);
        Set<String> right = tokens(b);
        if (left.isEmpty() || right.isEmpty()) {
            return 0;
        }
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        return intersection.size() / (double) union.size();
    }

    private static Set<String> tokens(String value) {
        Set<String> out = new HashSet<>();
        for (String token : value.split("\\s+")) {
            if (token.length() >= 2) {
                out.add(token);
            }
        }
        return out;
    }

    static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                        * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }
}

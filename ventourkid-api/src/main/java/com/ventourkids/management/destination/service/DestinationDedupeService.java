package com.ventourkids.management.destination.service;

import com.ventourkids.common.util.GeoDistanceUtil;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.repository.DestinationRepository;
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
 * Detects likely-duplicate destination partners on create/update.
 * Geo HARD match: distance &lt; {@link #DUPLICATE_RADIUS_METERS} when both sides have coordinates.
 */
@Service
public class DestinationDedupeService {

    public static final String STRENGTH_HARD = "HARD";
    public static final String STRENGTH_SOFT = "SOFT";

    /** Block create/update when haversine distance is below this threshold (meters). */
    public static final double DUPLICATE_RADIUS_METERS = 50.0;

    /** Advisory radius for nearby-but-not-identical pins. */
    private static final double SOFT_GEO_METERS = 150.0;

    private static final double NEAR_DEG = GeoDistanceUtil.nearDegrees(SOFT_GEO_METERS);

    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9\\s]");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private final DestinationRepository destinationRepository;

    public DestinationDedupeService(DestinationRepository destinationRepository) {
        this.destinationRepository = destinationRepository;
    }

    public record DestinationCandidate(
            String name,
            String address,
            String phone,
            Double latitude,
            Double longitude) {
    }

    public record DestinationDuplicateMatch(
            UUID destinationId,
            String name,
            String address,
            String phone,
            String email,
            Double latitude,
            Double longitude,
            String matchStrength,
            String reason,
            Double distanceMeters) {
    }

    public record DestinationDuplicateDetails(
            DestinationDuplicateMatch existingDestination,
            List<DestinationDuplicateMatch> matches) {
    }

    public List<DestinationDuplicateMatch> findMatches(DestinationCandidate candidate) {
        return findMatches(candidate, null);
    }

    public List<DestinationDuplicateMatch> findMatches(DestinationCandidate candidate, UUID excludeDestinationId) {
        if (candidate == null || !StringUtils.hasText(candidate.name())) {
            return List.of();
        }

        Map<UUID, DestinationDuplicateMatch> byId = new LinkedHashMap<>();
        for (Destination destination : loadCandidates(candidate)) {
            if (excludeDestinationId != null && excludeDestinationId.equals(destination.getId())) {
                continue;
            }
            evaluate(candidate, destination).ifPresent(match -> byId.putIfAbsent(match.destinationId(), match));
        }

        List<DestinationDuplicateMatch> matches = new ArrayList<>(byId.values());
        matches.sort(Comparator
                .comparing((DestinationDuplicateMatch m) -> STRENGTH_HARD.equals(m.matchStrength()) ? 0 : 1)
                .thenComparing(DestinationDuplicateMatch::name, String.CASE_INSENSITIVE_ORDER));
        return matches;
    }

    public Optional<DestinationDuplicateMatch> findHardMatch(DestinationCandidate candidate, UUID excludeDestinationId) {
        return findMatches(candidate, excludeDestinationId).stream()
                .filter(m -> STRENGTH_HARD.equals(m.matchStrength()))
                .findFirst();
    }

    public DestinationDuplicateDetails toDetails(DestinationDuplicateMatch hard, List<DestinationDuplicateMatch> all) {
        return new DestinationDuplicateDetails(hard, all == null ? List.of(hard) : all);
    }

    private List<Destination> loadCandidates(DestinationCandidate candidate) {
        Map<UUID, Destination> byId = new LinkedHashMap<>();

        String nameKey = normalizeName(candidate.name());
        if (StringUtils.hasText(nameKey)) {
            String token = nameKey.length() <= 4 ? nameKey : nameKey.substring(0, Math.min(12, nameKey.length()));
            for (Destination destination : destinationRepository.findTop20ByNameUnaccent("%" + token + "%")) {
                byId.putIfAbsent(destination.getId(), destination);
            }
            String raw = fold(candidate.name());
            if (StringUtils.hasText(raw)) {
                String rawToken = raw.length() <= 4 ? raw : raw.substring(0, Math.min(16, raw.length()));
                for (Destination destination : destinationRepository.findTop20ByNameUnaccent("%" + rawToken + "%")) {
                    byId.putIfAbsent(destination.getId(), destination);
                }
            }
        }

        String digits = phoneDigits(candidate.phone());
        if (digits.length() >= 9) {
            String suffix = digits.substring(digits.length() - 9);
            for (Destination destination : destinationRepository.findTop20ByPhoneDigitsContaining(suffix)) {
                byId.putIfAbsent(destination.getId(), destination);
            }
        }

        if (candidate.latitude() != null && candidate.longitude() != null) {
            double lat = candidate.latitude();
            double lng = candidate.longitude();
            for (Destination destination : destinationRepository.findNear(
                    lat - NEAR_DEG, lat + NEAR_DEG, lng - NEAR_DEG, lng + NEAR_DEG)) {
                byId.putIfAbsent(destination.getId(), destination);
            }
        }

        return List.copyOf(byId.values());
    }

    private Optional<DestinationDuplicateMatch> evaluate(DestinationCandidate candidate, Destination existing) {
        String candName = normalizeName(candidate.name());
        String existName = normalizeName(existing.getName());
        String candPhone = phoneDigits(candidate.phone());
        String existPhone = phoneDigits(existing.getPhone());
        String candAddr = normalizeAddress(candidate.address());
        String existAddr = normalizeAddress(existing.getAddress());

        if (candPhone.length() >= 9 && existPhone.length() >= 9
                && candPhone.substring(candPhone.length() - 9).equals(existPhone.substring(existPhone.length() - 9))) {
            return Optional.of(toMatch(existing, STRENGTH_HARD, "Trùng số điện thoại", null));
        }

        if (StringUtils.hasText(candName) && candName.equals(existName)) {
            return Optional.of(toMatch(existing, STRENGTH_HARD, "Trùng tên đối tác", null));
        }

        double nameScore = tokenJaccard(candName, existName);
        boolean addressSimilar = addressesSimilar(candAddr, existAddr);

        if (nameScore >= 0.72 && addressSimilar) {
            return Optional.of(toMatch(existing, STRENGTH_HARD, "Tên và địa chỉ gần giống", null));
        }

        Double distanceMeters = null;
        if (candidate.latitude() != null && candidate.longitude() != null
                && existing.getLatitude() != null && existing.getLongitude() != null) {
            distanceMeters = GeoDistanceUtil.haversineMeters(
                    candidate.latitude(), candidate.longitude(),
                    existing.getLatitude(), existing.getLongitude());

            if (distanceMeters < DUPLICATE_RADIUS_METERS) {
                return Optional.of(toMatch(existing, STRENGTH_HARD,
                        String.format(Locale.ROOT, "Trùng vị trí bản đồ (%.0fm)", distanceMeters),
                        distanceMeters));
            }
            if (distanceMeters < SOFT_GEO_METERS && (nameScore >= 0.35 || addressSimilar)) {
                return Optional.of(toMatch(existing, STRENGTH_SOFT,
                        String.format(Locale.ROOT,
                                "Gần vị trí bản đồ (%.0fm) — kiểm tra trước khi tạo mới", distanceMeters),
                        distanceMeters));
            }
        }

        if (nameScore >= 0.5 || (nameScore >= 0.4 && addressSimilar)) {
            return Optional.of(toMatch(existing, STRENGTH_SOFT, "Có thể trùng — kiểm tra trước khi tạo mới", distanceMeters));
        }

        return Optional.empty();
    }

    private static DestinationDuplicateMatch toMatch(
            Destination destination, String strength, String reason, Double distanceMeters) {
        return new DestinationDuplicateMatch(
                destination.getId(),
                destination.getName(),
                destination.getAddress(),
                destination.getPhone(),
                destination.getEmail(),
                destination.getLatitude(),
                destination.getLongitude(),
                strength,
                reason,
                distanceMeters);
    }

    static String normalizeName(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String folded = fold(value);
        folded = NON_ALNUM.matcher(folded).replaceAll(" ");
        return MULTI_SPACE.matcher(folded).replaceAll(" ").trim();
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
}

package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SchoolTourRequestDetailService {
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final BookingRepository bookingRepository;
    private final TourPackageRepository tourPackageRepository;

    @Transactional(readOnly = true)
    public Optional<SchoolTourRequestDetail> findDetailsForAccount(UUID accountId, String keyword, int limit) {
        if (accountId == null) {
            return Optional.empty();
        }
        Optional<SchoolRepresentativeProfile> profileOpt = schoolRepresentativeProfileRepository.findByAccount_Id(accountId);
        if (profileOpt.isEmpty()) {
            return Optional.empty();
        }
        SchoolRepresentativeProfile profile = profileOpt.get();
        UUID profileId = profile.getId();
        UUID schoolId = profile.getSchool() != null ? profile.getSchool().getId() : null;

        List<Booking> allBookings = new java.util.ArrayList<>(schoolId != null
                ? bookingRepository.findBySchoolIdOrSchoolRepresentativeProfileId(schoolId, profileId)
                : bookingRepository.findBySchoolRepresentativeProfileId(profileId));
        allBookings.sort((left, right) -> right.getUpdatedAt().compareTo(left.getUpdatedAt()));

        Set<UUID> packageIds = allBookings.stream()
                .map(Booking::getTourPackageId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<UUID, String> packageNames = tourPackageRepository.findAllById(packageIds).stream()
                .collect(Collectors.toMap(TourPackage::getId, TourPackage::getName, (a, b) -> a, LinkedHashMap::new));

        String normalizedKeyword = normalize(keyword);
        List<SchoolTourRequestFact> facts = allBookings.stream()
                .filter(booking -> matchesKeyword(booking, packageNames.get(booking.getTourPackageId()), normalizedKeyword))
                .limit(Math.max(1, limit))
                .map(booking -> toFact(booking, packageNames.get(booking.getTourPackageId())))
                .toList();

        String schoolName = profile.getSchool() != null ? profile.getSchool().getName() : null;
        return Optional.of(new SchoolTourRequestDetail(schoolName, allBookings.size(), facts));
    }

    private SchoolTourRequestFact toFact(Booking booking, String packageName) {
        return new SchoolTourRequestFact(
                booking.getId(),
                booking.getTourPackageId(),
                booking.getStatus().name(),
                packageName,
                booking.getDesiredTourDate(),
                booking.getExpectedStudentCount(),
                booking.getTargetGrade(),
                booking.getUpdatedAt() != null ? booking.getUpdatedAt().toString() : null
        );
    }

    private boolean matchesKeyword(Booking booking, String packageName, String normalizedKeyword) {
        if (normalizedKeyword == null) {
            return true;
        }
        if (booking.getId() != null && booking.getId().toString().contains(normalizedKeyword)) {
            return true;
        }
        String status = booking.getStatus() != null ? booking.getStatus().name() : "";
        if (normalize(status) != null && normalize(status).contains(normalizedKeyword)) {
            return true;
        }
        String normalizedPackage = normalize(packageName);
        return normalizedPackage != null && normalizedPackage.contains(normalizedKeyword);
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return null;
        }
        String withoutDiacritics = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        String normalized = withoutDiacritics
                .replace('đ', 'd')
                .replaceAll("[^\\p{L}\\p{N}\\s-]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return normalized.isBlank() ? null : normalized;
    }

    public record SchoolTourRequestDetail(
            String schoolName,
            int totalScopedRequests,
            List<SchoolTourRequestFact> matchingRequests
    ) {
    }

    public record SchoolTourRequestFact(
            UUID bookingId,
            UUID tourPackageId,
            String status,
            String tourName,
            LocalDate desiredTourDate,
            int expectedStudentCount,
            String targetGrade,
            String updatedAt
    ) {
    }
}

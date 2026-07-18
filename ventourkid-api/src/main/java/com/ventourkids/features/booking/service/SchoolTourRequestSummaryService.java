package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SchoolTourRequestSummaryService {
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final BookingRepository bookingRepository;

    @Transactional(readOnly = true)
    public Optional<SchoolTourRequestSummary> summarizeForAccount(UUID accountId) {
        if (accountId == null) {
            return Optional.empty();
        }
        Optional<SchoolRepresentativeProfile> profile = schoolRepresentativeProfileRepository.findByAccount_Id(accountId);
        if (profile.isEmpty()) {
            return Optional.empty();
        }
        UUID profileId = profile.get().getId();
        long total = bookingRepository.countBySchoolRepresentativeProfileId(profileId);
        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (BookingStatus status : BookingStatus.values()) {
            statusCounts.put(status.name(), 0L);
        }
        for (Object[] row : bookingRepository.countByStatusForSchoolRepresentativeProfile(profileId)) {
            statusCounts.put(((BookingStatus) row[0]).name(), (Long) row[1]);
        }
        String schoolName = profile.get().getSchool() != null ? profile.get().getSchool().getName() : null;
        return Optional.of(new SchoolTourRequestSummary(schoolName, total, statusCounts));
    }

    public record SchoolTourRequestSummary(
            String schoolName,
            long totalRequestCount,
            Map<String, Long> statusCounts
    ) {
    }
}

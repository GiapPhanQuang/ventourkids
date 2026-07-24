package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SchoolTourRequestSummaryServiceTest {

    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    @Mock
    private BookingRepository bookingRepository;

    @InjectMocks
    private SchoolTourRequestSummaryService service;

    @Test
    void summarizeForAccount_aggregatesStatusCounts() {
        UUID accountId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setId(profileId);
        School school = new School();
        school.setName("THCS Demo");
        profile.setSchool(school);

        when(schoolRepresentativeProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.of(profile));
        when(bookingRepository.countBySchoolRepresentativeProfileId(profileId)).thenReturn(2L);
        when(bookingRepository.countByStatusForSchoolRepresentativeProfile(profileId)).thenReturn(List.of(
                new Object[]{BookingStatus.PENDING, 1L},
                new Object[]{BookingStatus.CONFIRMED, 1L}
        ));

        Optional<SchoolTourRequestSummaryService.SchoolTourRequestSummary> summary =
                service.summarizeForAccount(accountId);

        assertTrue(summary.isPresent());
        assertEquals("THCS Demo", summary.get().schoolName());
        assertEquals(2L, summary.get().totalRequestCount());
        assertEquals(1L, summary.get().statusCounts().get("PENDING"));
        assertEquals(1L, summary.get().statusCounts().get("CONFIRMED"));
    }
}

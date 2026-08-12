package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SchoolTourRequestDetailServiceTest {

    @Mock
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;

    @InjectMocks
    private SchoolTourRequestDetailService service;

    @Test
    void findDetailsForAccount_returnsScopedBookingsOnly() {
        UUID accountId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        UUID packageId = UUID.randomUUID();

        School school = new School();
        school.setId(schoolId);
        school.setName("THCS ABC");
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setId(profileId);
        profile.setSchool(school);
        when(schoolRepresentativeProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.of(profile));

        Booking booking = new Booking();
        booking.setId(UUID.randomUUID());
        booking.setSchoolRepresentativeProfileId(profileId);
        booking.setSchoolId(schoolId);
        booking.setTourPackageId(packageId);
        booking.setStatus(BookingStatus.PENDING);
        booking.setDesiredTourDate(LocalDate.of(2026, 9, 10));
        booking.setExpectedStudentCount(35);
        booking.setTargetGrade("Lớp 5");
        setUpdatedAt(booking, Instant.parse("2026-08-04T08:00:00Z"));
        when(bookingRepository.findBySchoolIdOrSchoolRepresentativeProfileId(schoolId, profileId)).thenReturn(List.of(booking));

        TourPackage pkg = new TourPackage();
        pkg.setId(packageId);
        pkg.setName("Tour Đà Lạt");
        when(tourPackageRepository.findAllById(any())).thenReturn(List.of(pkg));

        Optional<SchoolTourRequestDetailService.SchoolTourRequestDetail> result =
                service.findDetailsForAccount(accountId, "da lat", 5);

        assertTrue(result.isPresent());
        assertEquals("THCS ABC", result.get().schoolName());
        assertEquals(1, result.get().matchingRequests().size());
        assertEquals("Tour Đà Lạt", result.get().matchingRequests().get(0).tourName());
    }

    private void setUpdatedAt(Booking booking, Instant updatedAt) {
        try {
            var field = Booking.class.getDeclaredField("updatedAt");
            field.setAccessible(true);
            field.set(booking, updatedAt);
        } catch (ReflectiveOperationException ex) {
            throw new RuntimeException(ex);
        }
    }
}

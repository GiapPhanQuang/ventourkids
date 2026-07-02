package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RosterAuthorizationServiceTest {
    private final SchoolRepresentativeProfileRepository profileRepository =
            mock(SchoolRepresentativeProfileRepository.class);
    private final RosterAuthorizationService service = new RosterAuthorizationService(profileRepository);

    @Test
    void canImportRosterForBooking_AllowsAdminAcrossSchools() {
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");

        boolean allowed = service.canImportRosterForBooking(UUID.randomUUID(), Set.of("ROLE_ADMIN"), booking);

        assertThat(allowed).isTrue();
    }

    @Test
    void canImportRosterForBooking_AllowsSchoolRepresentativeForOwnSchool() {
        UUID accountId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        Booking booking = new Booking(UUID.randomUUID(), schoolId, "2026-2027");
        SchoolRepresentativeProfile profile = mockProfile(schoolId);
        when(profileRepository.findByAccountId(accountId)).thenReturn(Optional.of(profile));

        boolean allowed = service.canImportRosterForBooking(accountId, Set.of("ROLE_SCHOOL_REPRESENTATIVE"), booking);

        assertThat(allowed).isTrue();
    }

    @Test
    void canImportRosterForBooking_DeniesSchoolRepresentativeForAnotherSchool() {
        UUID accountId = UUID.randomUUID();
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");
        SchoolRepresentativeProfile profile = mockProfile(UUID.randomUUID());
        when(profileRepository.findByAccountId(accountId)).thenReturn(Optional.of(profile));

        boolean allowed = service.canImportRosterForBooking(accountId, Set.of("ROLE_SCHOOL_REPRESENTATIVE"), booking);

        assertThat(allowed).isFalse();
    }

    private SchoolRepresentativeProfile mockProfile(UUID schoolId) {
        School school = mock(School.class);
        SchoolRepresentativeProfile profile = mock(SchoolRepresentativeProfile.class);
        when(school.getId()).thenReturn(schoolId);
        when(profile.getSchool()).thenReturn(school);
        return profile;
    }
}

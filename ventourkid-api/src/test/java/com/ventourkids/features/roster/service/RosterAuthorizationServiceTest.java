package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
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
    void canImportRoster_RequiresRosterViewPermission() {
        var withPerm = new UsernamePasswordAuthenticationToken(
                "u", "p", List.of(new SimpleGrantedAuthority("ROSTER_VIEW")));
        var without = new UsernamePasswordAuthenticationToken(
                "u", "p", List.of(new SimpleGrantedAuthority("BOOKING_VIEW")));

        assertThat(service.canImportRoster(withPerm)).isTrue();
        assertThat(service.canImportRoster(without)).isFalse();
    }

    @Test
    void canImportRosterForBooking_AllowsCrossSchoolWhenBookingView() {
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");

        boolean allowed = service.canImportRosterForBooking(
                UUID.randomUUID(),
                Set.of("ROSTER_VIEW", "BOOKING_VIEW"),
                booking);

        assertThat(allowed).isTrue();
    }

    @Test
    void canImportRosterForBooking_DeniesWithoutRosterViewEvenWithBookingView() {
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");

        boolean allowed = service.canImportRosterForBooking(
                UUID.randomUUID(),
                Set.of("BOOKING_VIEW"),
                booking);

        assertThat(allowed).isFalse();
    }

    @Test
    void canImportRosterForBooking_AllowsSchoolRepresentativeForOwnSchool() {
        UUID accountId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        Booking booking = new Booking(UUID.randomUUID(), schoolId, "2026-2027");
        SchoolRepresentativeProfile profile = mockProfile(schoolId);
        when(profileRepository.findByAccountId(accountId)).thenReturn(Optional.of(profile));

        boolean allowed = service.canImportRosterForBooking(
                accountId, Set.of("ROSTER_VIEW"), booking);

        assertThat(allowed).isTrue();
    }

    @Test
    void canImportRosterForBooking_DeniesSchoolRepresentativeForAnotherSchool() {
        UUID accountId = UUID.randomUUID();
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");
        SchoolRepresentativeProfile profile = mockProfile(UUID.randomUUID());
        when(profileRepository.findByAccountId(accountId)).thenReturn(Optional.of(profile));

        boolean allowed = service.canImportRosterForBooking(
                accountId, Set.of("ROSTER_VIEW"), booking);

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

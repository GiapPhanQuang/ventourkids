package com.ventourkids.features.booking.controller;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.repository.TourManagerProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class BookingActorResolver {

    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final SalesStaffProfileRepository salesStaffProfileRepository;
    private final TourManagerProfileRepository tourManagerProfileRepository;

    public BookingActorResolver(SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            SalesStaffProfileRepository salesStaffProfileRepository,
            TourManagerProfileRepository tourManagerProfileRepository) {
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.salesStaffProfileRepository = salesStaffProfileRepository;
        this.tourManagerProfileRepository = tourManagerProfileRepository;
    }

    /**
     * @throws AppException {@code BKG_PROFILE_NOT_FOUND} (409) if the JWT carries a
     *         booking-relevant role (e.g. because the account's role was reassigned
     *         directly in the database) but no matching profile row exists yet.
     *         This is deliberately NOT a silent null — every downstream ownership
     *         check in BookingService/BookingVersionService/ContractService assumes
     *         profileId is non-null whenever the actor has one of these 3 roles, and
     *         would otherwise fail with an opaque NullPointerException → generic 500.
     */
    public BookingActor resolve(Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .collect(Collectors.toSet());

        UUID profileId = null;
        if (roles.contains("SCHOOL_REPRESENTATIVE")) {
            profileId = requireProfile(schoolRepresentativeProfileRepository.findByAccount_Id(accountId),
                    p -> p.getId(), accountId, "SCHOOL_REPRESENTATIVE");
        } else if (roles.contains("SALES_STAFF")) {
            profileId = requireProfile(salesStaffProfileRepository.findByAccount_Id(accountId),
                    p -> p.getId(), accountId, "SALES_STAFF");
        } else if (roles.contains("TOUR_MANAGER")) {
            profileId = requireProfile(tourManagerProfileRepository.findByAccount_Id(accountId),
                    p -> p.getId(), accountId, "TOUR_MANAGER");
        }

        return new BookingActor(accountId, roles, profileId);
    }

    private <T> UUID requireProfile(Optional<T> profile, Function<T, UUID> idExtractor, UUID accountId, String role) {
        return profile.map(idExtractor).orElseThrow(() -> new AppException("BKG_PROFILE_NOT_FOUND",
                "Account " + accountId + " has role " + role + " but no matching profile record — "
                        + "the role assignment and profile creation are out of sync (likely a manual DB role "
                        + "change without creating the corresponding profile row). This is an Identity/Auth "
                        + "data issue, not a booking bug.",
                HttpStatus.CONFLICT));
    }
}

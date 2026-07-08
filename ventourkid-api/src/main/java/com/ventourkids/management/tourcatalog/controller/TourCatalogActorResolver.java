package com.ventourkids.management.tourcatalog.controller;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.repository.AdminProfileRepository;
import com.ventourkids.features.identity.repository.SalesStaffProfileRepository;
import com.ventourkids.features.identity.repository.TourManagerProfileRepository;
import com.ventourkids.features.identity.repository.TourOperatorStaffProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Resolves the authenticated account to a staff profile id for the
 * {@code created_by_staff_profile_id}/{@code updated_by_staff_profile_id}
 * audit columns (ERD). Mirrors the BookingActorResolver precedent.
 *
 * <p>With dynamic permissions (ADR-05) any granted role may manage packages,
 * so we probe the staff profile tables in priority order: Tour Operator Staff
 * (UC-OPS-15 primary actor) → Tour Manager → Admin → Sales Staff. An account
 * whose role was changed manually in the DB without a matching profile fails
 * fast with PKG_STAFF_PROFILE_NOT_FOUND (409) — same class of data problem as
 * BKG_PROFILE_NOT_FOUND (documented EDS amendment, see final report).</p>
 */
@Component
public class TourCatalogActorResolver {

    /** Resolved actor: JWT account id + the matching staff profile id. */
    public record TourCatalogActor(UUID accountId, UUID staffProfileId) {
    }

    private final TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository;
    private final TourManagerProfileRepository tourManagerProfileRepository;
    private final AdminProfileRepository adminProfileRepository;
    private final SalesStaffProfileRepository salesStaffProfileRepository;

    public TourCatalogActorResolver(TourOperatorStaffProfileRepository tourOperatorStaffProfileRepository,
            TourManagerProfileRepository tourManagerProfileRepository,
            AdminProfileRepository adminProfileRepository,
            SalesStaffProfileRepository salesStaffProfileRepository) {
        this.tourOperatorStaffProfileRepository = tourOperatorStaffProfileRepository;
        this.tourManagerProfileRepository = tourManagerProfileRepository;
        this.adminProfileRepository = adminProfileRepository;
        this.salesStaffProfileRepository = salesStaffProfileRepository;
    }

    public TourCatalogActor resolve(Authentication authentication) {
        UUID accountId = UUID.fromString(authentication.getName());
        UUID staffProfileId = tourOperatorStaffProfileRepository.findByAccount_Id(accountId)
                .map(profile -> profile.getId())
                .or(() -> tourManagerProfileRepository.findByAccount_Id(accountId).map(profile -> profile.getId()))
                .or(() -> adminProfileRepository.findByAccount_Id(accountId).map(profile -> profile.getId()))
                .or(() -> salesStaffProfileRepository.findByAccount_Id(accountId).map(profile -> profile.getId()))
                .orElseThrow(() -> new AppException("PKG_STAFF_PROFILE_NOT_FOUND",
                        "Your account has no matching staff profile record. Please contact an administrator.",
                        HttpStatus.CONFLICT));
        return new TourCatalogActor(accountId, staffProfileId);
    }
}

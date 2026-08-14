package com.ventourkids.features.livestream.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;
import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.entity.LivestreamStatus;
import com.ventourkids.features.livestream.repository.LivestreamSessionAudienceRepository;
import com.ventourkids.features.parent.service.TripFieldGrantService;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Kiểm soát truy cập livestream theo tour / xe / audience scope (KTBMS-MEDIA-OPPLAN-001).
 */
@Service
@Transactional(readOnly = true)
public class LivestreamAccessService {

    /** Quyền/role được xem mọi livestream — audience chỉ áp dụng phụ huynh. */
    private static final Set<String> STAFF_WATCH_ALL_AUTHORITIES = Set.of(
            "LIVESTREAM_MANAGE",
            "ROLE_ADMIN",
            "ROLE_TOUR_MANAGER",
            "ROLE_TOUR_OPERATOR_STAFF");

    private final JdbcTemplate jdbcTemplate;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationCheckpointRepository operationCheckpointRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final LivestreamSessionAudienceRepository audienceRepository;
    private final TripFieldGrantService tripFieldGrantService;
    private final SchoolTourAccessService schoolTourAccessService;

    public LivestreamAccessService(
            JdbcTemplate jdbcTemplate,
            OperationPlanRepository operationPlanRepository,
            OperationVehicleRepository operationVehicleRepository,
            OperationCheckpointRepository operationCheckpointRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            LivestreamSessionAudienceRepository audienceRepository,
            TripFieldGrantService tripFieldGrantService,
            SchoolTourAccessService schoolTourAccessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.operationPlanRepository = operationPlanRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.operationCheckpointRepository = operationCheckpointRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.audienceRepository = audienceRepository;
        this.tripFieldGrantService = tripFieldGrantService;
        this.schoolTourAccessService = schoolTourAccessService;
    }

    public void assertCanStartGuide(UUID guideAccountId, UUID tourId, UUID operationVehicleId) {
        if (hasStaffOverride()) {
            validateTourAndVehicle(tourId, operationVehicleId);
            return;
        }

        OperationVehicle vehicle = requireVehicleOnTour(tourId, operationVehicleId);
        requireTourInProgress(tourId);

        if (tripFieldGrantService.hasActive(
                guideAccountId, tourId, TripFieldGrantService.CAP_LIVESTREAM_PUBLISH, operationVehicleId)) {
            return;
        }

        TourGuideProfile guideProfile = tourGuideProfileRepository.findByAccount_Id(guideAccountId)
                .orElseThrow(() -> new AppException(
                        "LIV-007", "Tour guide profile not found for this account", HttpStatus.FORBIDDEN));

        if (!guideProfile.getId().equals(vehicle.getTourGuideProfileId())
                && !isAccompanyingGuideOnVehicle(guideAccountId, tourId, operationVehicleId)) {
            throw new AppException(
                    "LIV-007", "You are not assigned to broadcast for this vehicle", HttpStatus.FORBIDDEN);
        }
    }

    /** Guide ranked on vehicle via accompanying roster (not only tour_guide_profile_id). */
    public boolean isAccompanyingGuideOnVehicle(UUID guideAccountId, UUID tourId, UUID operationVehicleId) {
        Boolean match = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM booking_roster_accompanying bra
                    JOIN user_profiles guide ON guide.id = bra.user_profile_id
                    WHERE bra.operation_plan_id = ?
                      AND bra.operation_vehicle_id = ?
                      AND bra.participant_role = 'TOUR_GUIDE'
                      AND bra.roster_status = 'ACTIVE'
                      AND guide.account_id = ?
                      AND guide.role_type = 'TOUR_GUIDE'
                      AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                )
                """,
                Boolean.class,
                tourId,
                operationVehicleId,
                guideAccountId);
        return Boolean.TRUE.equals(match);
    }

    public List<UUID> findGuideVehicleIds(UUID guideAccountId, UUID tourId) {
        return jdbcTemplate.query("""
                SELECT ov.id
                FROM operation_vehicles ov
                WHERE ov.operation_plan_id = ?
                  AND (
                      EXISTS (
                          SELECT 1
                          FROM user_profiles guide
                          WHERE guide.id = ov.tour_guide_profile_id
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying bra
                          JOIN user_profiles guide ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = ov.operation_plan_id
                            AND bra.operation_vehicle_id = ov.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                  )
                ORDER BY ov.created_at ASC
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                tourId,
                guideAccountId,
                guideAccountId);
    }

    public void assertCanWatch(UUID accountId, LivestreamSession session) {
        if (!canWatchSession(accountId, session)) {
            throw new AppException(
                    "LIV-006", "You are not allowed to watch this livestream session", HttpStatus.FORBIDDEN);
        }
    }

    /**
     * VOD / replay: parents keep access after trip link becomes {@code EXPIRED}
     * (tour COMPLETED), matching media retention access rules.
     */
    public void assertCanWatchReplay(UUID accountId, LivestreamSession session) {
        if (!canWatchReplay(accountId, session)) {
            throw new AppException(
                    "LIV-006", "You are not allowed to watch this recording", HttpStatus.FORBIDDEN);
        }
    }

    public boolean canWatchReplay(UUID accountId, LivestreamSession session) {
        if (session == null) {
            return false;
        }
        if (session.getStatus() != LivestreamStatus.ENDED) {
            return canWatchSession(accountId, session);
        }
        if (hasStaffWatchAll()) {
            return true;
        }
        if (isTourGuideAccount(accountId)) {
            return true;
        }
        if (schoolTourAccessService.canAccessTourAsSchoolRep(accountId, session.getTourId())) {
            return true;
        }
        if (session.getOperationVehicleId() == null) {
            return false;
        }
        if (hasAuthority("LIVESTREAM_VIEW") && hasActiveTeacherAssignment(accountId, session)) {
            return true;
        }
        if (hasParentLinkForReplay(accountId, session.getTourId())) {
            return parentAllowedByAudienceForReplay(accountId, session);
        }
        return tripFieldGrantService.hasActive(
                accountId,
                session.getTourId(),
                TripFieldGrantService.CAP_LIVESTREAM_VIEW,
                session.getOperationVehicleId());
    }

    public boolean canWatchSession(UUID accountId, LivestreamSession session) {
        if (session == null) {
            return false;
        }
        // Operator / Manager / Admin / LIVESTREAM_MANAGE: xem tất cả — không áp audience.
        if (hasStaffWatchAll()) {
            return true;
        }
        if (isTourGuideAccount(accountId)) {
            return true;
        }

        // Đại diện trường — mọi xe của tour thuộc trường mình.
        if (schoolTourAccessService.canAccessTourAsSchoolRep(accountId, session.getTourId())) {
            return true;
        }

        if (session.getOperationVehicleId() == null) {
            return false;
        }

        // Giáo viên theo phân công xe/tour (không dùng ma trận audience của parent).
        if (hasAuthority("LIVESTREAM_VIEW") && hasActiveTeacherAssignment(accountId, session)) {
            return true;
        }

        boolean parentOnTour = hasActiveParentLink(accountId, session.getTourId());
        if (parentOnTour) {
            // Phụ huynh (kể cả đang có trip-field grant): chỉ audience scope quyết định.
            return parentAllowedByAudience(accountId, session);
        }

        // Người lớn đi kèm / grant hiện trường — theo xe được cấp, không phải parent audience.
        return tripFieldGrantService.hasActive(
                accountId,
                session.getTourId(),
                TripFieldGrantService.CAP_LIVESTREAM_VIEW,
                session.getOperationVehicleId());
    }

    /** Phụ huynh được xem session theo audienceScope đã gắn trên phiên. */
    public boolean parentAllowedByAudience(UUID accountId, LivestreamSession session) {
        LivestreamAudienceScope scope = session.getAudienceScope() != null
                ? session.getAudienceScope() : LivestreamAudienceScope.VEHICLE;
        return switch (scope) {
            case TOUR -> true;
            case VEHICLE -> resolveParentVehicleIds(accountId, session.getTourId())
                    .contains(session.getOperationVehicleId());
            case SELECTED_VEHICLES -> {
                Set<UUID> audienceVehicleIds = audienceRepository.findBySessionId(session.getId()).stream()
                        .map(a -> a.getOperationVehicleId())
                        .collect(Collectors.toSet());
                if (audienceVehicleIds.isEmpty()) {
                    yield false;
                }
                Set<UUID> parentVehicleIds = resolveParentVehicleIds(accountId, session.getTourId());
                yield parentVehicleIds.stream().anyMatch(audienceVehicleIds::contains);
            }
        };
    }

    /** Audience check for VOD — includes EXPIRED parent links and historical vehicle rosters. */
    public boolean parentAllowedByAudienceForReplay(UUID accountId, LivestreamSession session) {
        LivestreamAudienceScope scope = session.getAudienceScope() != null
                ? session.getAudienceScope() : LivestreamAudienceScope.VEHICLE;
        return switch (scope) {
            case TOUR -> true;
            case VEHICLE -> resolveParentVehicleIdsForReplay(accountId, session.getTourId())
                    .contains(session.getOperationVehicleId());
            case SELECTED_VEHICLES -> {
                Set<UUID> audienceVehicleIds = audienceRepository.findBySessionId(session.getId()).stream()
                        .map(a -> a.getOperationVehicleId())
                        .collect(Collectors.toSet());
                if (audienceVehicleIds.isEmpty()) {
                    yield false;
                }
                Set<UUID> parentVehicleIds = resolveParentVehicleIdsForReplay(accountId, session.getTourId());
                yield parentVehicleIds.stream().anyMatch(audienceVehicleIds::contains);
            }
        };
    }

    public List<UUID> resolveNotificationRecipientAccountIds(LivestreamSession session) {
        LivestreamAudienceScope scope = session.getAudienceScope() != null
                ? session.getAudienceScope() : LivestreamAudienceScope.VEHICLE;
        return switch (scope) {
            case TOUR -> findParentAccountIdsForTour(session.getTourId());
            case VEHICLE -> findParentAccountIdsForVehicle(session.getTourId(), session.getOperationVehicleId());
            case SELECTED_VEHICLES -> {
                List<UUID> vehicleIds = audienceRepository.findBySessionId(session.getId()).stream()
                        .map(a -> a.getOperationVehicleId())
                        .toList();
                yield findParentAccountIdsForVehicles(session.getTourId(), vehicleIds);
            }
        };
    }

    public void validateCheckpointOnTour(UUID tourId, UUID checkpointId) {
        OperationCheckpoint checkpoint = operationCheckpointRepository.findById(checkpointId)
                .orElseThrow(() -> new AppException(
                        "LIV-008", "Checkpoint not found for this tour", HttpStatus.NOT_FOUND));
        if (!tourId.equals(checkpoint.getOperationPlanId())) {
            throw new AppException(
                    "LIV-008", "Checkpoint does not belong to this tour", HttpStatus.NOT_FOUND);
        }
    }

    public void validateAudienceVehicles(
            UUID tourId,
            UUID broadcasterVehicleId,
            LivestreamAudienceScope scope,
            List<UUID> audienceVehicleIds) {
        if (scope != LivestreamAudienceScope.SELECTED_VEHICLES) {
            return;
        }
        if (audienceVehicleIds == null || audienceVehicleIds.isEmpty()) {
            throw new AppException(
                    "LIV-010", "audienceVehicleIds is required for SELECTED_VEHICLES scope", HttpStatus.BAD_REQUEST);
        }
        Set<UUID> unique = new HashSet<>(audienceVehicleIds);
        if (!unique.contains(broadcasterVehicleId)) {
            throw new AppException(
                    "LIV-010", "audienceVehicleIds must include the broadcaster vehicle", HttpStatus.BAD_REQUEST);
        }
        for (UUID vehicleId : unique) {
            requireVehicleOnTour(tourId, vehicleId);
        }
    }

    private void validateTourAndVehicle(UUID tourId, UUID operationVehicleId) {
        requireTourExists(tourId);
        requireVehicleOnTour(tourId, operationVehicleId);
    }

    private OperationVehicle requireVehicleOnTour(UUID tourId, UUID operationVehicleId) {
        OperationVehicle vehicle = operationVehicleRepository.findById(operationVehicleId)
                .orElseThrow(() -> new AppException(
                        "LIV-008", "Operation vehicle not found", HttpStatus.NOT_FOUND));
        if (!tourId.equals(vehicle.getOperationPlanId())) {
            throw new AppException(
                    "LIV-008", "Operation vehicle does not belong to this tour", HttpStatus.NOT_FOUND);
        }
        return vehicle;
    }

    private void requireTourExists(UUID tourId) {
        operationPlanRepository.findById(tourId)
                .orElseThrow(() -> new AppException(
                        "LIV-008", "Tour not found", HttpStatus.NOT_FOUND));
    }

    private void requireTourInProgress(UUID tourId) {
        OperationPlan plan = operationPlanRepository.findById(tourId)
                .orElseThrow(() -> new AppException(
                        "LIV-008", "Tour not found", HttpStatus.NOT_FOUND));
        if (plan.getStatus() != OperationPlanStatus.IN_PROGRESS) {
            throw new AppException(
                    "LIV-011", "Tour must be IN_PROGRESS to start a livestream", HttpStatus.CONFLICT);
        }
    }

    private boolean hasStaffOverride() {
        return hasStaffWatchAll();
    }

    private boolean hasStaffWatchAll() {
        return hasAnyAuthority(STAFF_WATCH_ALL_AUTHORITIES);
    }

    private boolean hasAuthority(String authority) {
        return hasAnyAuthority(Set.of(authority));
    }

    private boolean hasAnyAuthority(Set<String> requiredAuthorities) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();
        if (authorities == null) {
            return false;
        }
        return authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(requiredAuthorities::contains);
    }

    private boolean isTourGuideAccount(UUID accountId) {
        return tourGuideProfileRepository.findByAccount_Id(accountId).isPresent();
    }

    private boolean hasActiveTeacherAssignment(UUID accountId, LivestreamSession session) {
        if (accountId == null || session == null || session.getTourId() == null) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM booking_roster_accompanying accompanying
                WHERE accompanying.operation_plan_id = ?
                  AND accompanying.account_id = ?
                  AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND accompanying.roster_status = 'ACTIVE'
                  AND (
                        ?::uuid IS NULL
                     OR accompanying.operation_vehicle_id IS NULL
                     OR accompanying.operation_vehicle_id = ?::uuid
                     OR ? = 'TOUR'
                  )
                """,
                Integer.class,
                session.getTourId(),
                accountId,
                session.getOperationVehicleId(),
                session.getOperationVehicleId(),
                session.getAudienceScope() == null ? "VEHICLE" : session.getAudienceScope().name());
        return count != null && count > 0;
    }

    private boolean hasActiveParentLink(UUID accountId, UUID tourId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM parent_links pl
                WHERE pl.operation_plan_id = ?
                  AND pl.status = 'ACTIVE'
                  AND pl.link_type = 'TRIP'
                  AND (pl.expires_at IS NULL OR pl.expires_at > now())
                  AND (
                        pl.parent_user_id = ?
                     OR pl.parent_profile_id IN (
                            SELECT up.id
                            FROM user_profiles up
                            WHERE up.account_id = ?
                              AND up.role_type = 'PARENT'
                        )
                  )
                """,
                Integer.class,
                tourId,
                accountId,
                accountId);
        return count != null && count > 0;
    }

    /** ACTIVE or EXPIRED trip links — needed after tour COMPLETED for VOD retention. */
    private boolean hasParentLinkForReplay(UUID accountId, UUID tourId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM parent_links pl
                WHERE pl.operation_plan_id = ?
                  AND pl.link_type = 'TRIP'
                  AND pl.status IN ('ACTIVE', 'EXPIRED')
                  AND (
                        pl.parent_user_id = ?
                     OR pl.parent_profile_id IN (
                            SELECT up.id
                            FROM user_profiles up
                            WHERE up.account_id = ?
                              AND up.role_type = 'PARENT'
                        )
                  )
                """,
                Integer.class,
                tourId,
                accountId,
                accountId);
        return count != null && count > 0;
    }

    public Set<UUID> resolveParentVehicleIds(UUID accountId, UUID tourId) {
        List<UUID> fromRoster = jdbcTemplate.query("""
                SELECT DISTINCT ovr.operation_vehicle_id AS vehicle_id
                FROM parent_links pl
                JOIN booking_roster_students brs ON brs.id = pl.roster_student_id
                JOIN operation_vehicle_rosters ovr ON ovr.roster_student_id = brs.id
                    AND ovr.operation_plan_id = pl.operation_plan_id
                    AND ovr.active = true
                WHERE pl.operation_plan_id = ?
                  AND pl.status = 'ACTIVE'
                  AND pl.link_type = 'TRIP'
                  AND (pl.expires_at IS NULL OR pl.expires_at > now())
                  AND (
                        pl.parent_user_id = ?
                     OR pl.parent_profile_id IN (
                            SELECT up.id
                            FROM user_profiles up
                            WHERE up.account_id = ?
                              AND up.role_type = 'PARENT'
                        )
                  )
                  AND ovr.operation_vehicle_id IS NOT NULL
                """,
                (rs, rowNum) -> rs.getObject("vehicle_id", UUID.class),
                tourId,
                accountId,
                accountId);

        return fromRoster.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /** Historical vehicle assignment for VOD (includes EXPIRED links / inactive rosters). */
    public Set<UUID> resolveParentVehicleIdsForReplay(UUID accountId, UUID tourId) {
        List<UUID> fromRoster = jdbcTemplate.query("""
                SELECT DISTINCT ovr.operation_vehicle_id AS vehicle_id
                FROM parent_links pl
                JOIN booking_roster_students brs ON brs.id = pl.roster_student_id
                JOIN operation_vehicle_rosters ovr ON ovr.roster_student_id = brs.id
                    AND ovr.operation_plan_id = pl.operation_plan_id
                WHERE pl.operation_plan_id = ?
                  AND pl.link_type = 'TRIP'
                  AND pl.status IN ('ACTIVE', 'EXPIRED')
                  AND (
                        pl.parent_user_id = ?
                     OR pl.parent_profile_id IN (
                            SELECT up.id
                            FROM user_profiles up
                            WHERE up.account_id = ?
                              AND up.role_type = 'PARENT'
                        )
                  )
                  AND ovr.operation_vehicle_id IS NOT NULL
                """,
                (rs, rowNum) -> rs.getObject("vehicle_id", UUID.class),
                tourId,
                accountId,
                accountId);

        return fromRoster.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private List<UUID> findParentAccountIdsForTour(UUID tourId) {
        return jdbcTemplate.query("""
                SELECT DISTINCT COALESCE(pl.parent_user_id, up.account_id) AS account_id
                FROM parent_links pl
                LEFT JOIN user_profiles up ON up.id = pl.parent_profile_id
                    AND up.role_type = 'PARENT'
                WHERE pl.operation_plan_id = ?
                  AND pl.status = 'ACTIVE'
                  AND pl.link_type = 'TRIP'
                  AND (pl.expires_at IS NULL OR pl.expires_at > now())
                  AND COALESCE(pl.parent_user_id, up.account_id) IS NOT NULL
                """,
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                tourId);
    }

    private List<UUID> findParentAccountIdsForVehicle(UUID tourId, UUID vehicleId) {
        return findParentAccountIdsForVehicles(tourId, List.of(vehicleId));
    }

    private List<UUID> findParentAccountIdsForVehicles(UUID tourId, List<UUID> vehicleIds) {
        if (vehicleIds == null || vehicleIds.isEmpty()) {
            return List.of();
        }
        String placeholders = vehicleIds.stream().map(v -> "?").collect(Collectors.joining(", "));
        Object[] params = new Object[vehicleIds.size() + 1];
        params[0] = tourId;
        for (int i = 0; i < vehicleIds.size(); i++) {
            params[i + 1] = vehicleIds.get(i);
        }
        return jdbcTemplate.query("""
                SELECT DISTINCT COALESCE(pl.parent_user_id, up.account_id) AS account_id
                FROM parent_links pl
                LEFT JOIN user_profiles up ON up.id = pl.parent_profile_id
                    AND up.role_type = 'PARENT'
                JOIN booking_roster_students brs ON brs.id = pl.roster_student_id
                JOIN operation_vehicle_rosters ovr ON ovr.roster_student_id = brs.id
                    AND ovr.operation_plan_id = pl.operation_plan_id
                    AND ovr.active = true
                WHERE pl.operation_plan_id = ?
                  AND pl.status = 'ACTIVE'
                  AND pl.link_type = 'TRIP'
                  AND (pl.expires_at IS NULL OR pl.expires_at > now())
                  AND ovr.operation_vehicle_id IN (%s)
                  AND COALESCE(pl.parent_user_id, up.account_id) IS NOT NULL
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getObject("account_id", UUID.class),
                params);
    }
}

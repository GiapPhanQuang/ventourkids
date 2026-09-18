package com.ventourkids.features.tracking.service;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.AccessScope;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.AccessibleOperationsPage;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lists operation plans visible on the tracking dashboard, scoped by caller role
 * against the unified schema ({@code user_profiles}, {@code parent_links},
 * {@code operation_plans.staff} jsonb, {@code operation_vehicles.tour_guide_profile_id}).
 */
@Service
public class TrackingOperationQueryService {

    private static final Set<String> STAFF_ROLES = Set.of(
            AccountRole.ADMIN.name(),
            AccountRole.SALES_STAFF.name(),
            AccountRole.TOUR_OPERATOR_STAFF.name(),
            AccountRole.TOUR_MANAGER.name(),
            AccountRole.TOUR_GUIDE.name()
    );

    private final TrackingQueryJdbcRepository trackingQueryJdbcRepository;

    public TrackingOperationQueryService(TrackingQueryJdbcRepository trackingQueryJdbcRepository) {
        this.trackingQueryJdbcRepository = trackingQueryJdbcRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listAccessibleOperations(
            Authentication authentication,
            String keyword,
            int page,
            int size) {
        UUID accountId = UUID.fromString(authentication.getName());
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(code -> code.startsWith("ROLE_") ? code.substring(5) : code)
                .collect(Collectors.toSet());

        int pageSize = Math.max(1, Math.min(size, 100));
        int pageNumber = Math.max(0, page);
        int offset = pageNumber * pageSize;
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : "";

        AccessibleOperationsPage pageResult = trackingQueryJdbcRepository.findAccessibleOperationsPage(
                resolveScope(roles),
                accountId,
                normalizedKeyword,
                pageSize,
                offset);

        int totalPages = pageSize == 0 ? 0 : (int) Math.ceil((double) pageResult.totalElements() / pageSize);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("content", pageResult.content());
        payload.put("number", pageNumber);
        payload.put("size", pageSize);
        payload.put("totalElements", pageResult.totalElements());
        payload.put("totalPages", totalPages);
        return payload;
    }

    private AccessScope resolveScope(Set<String> roles) {
        // An accompanying parent keeps the PARENT role even though they may
        // receive field capabilities for one operation.  Never let an
        // additional role on that account broaden the parent tracking list.
        if (roles.contains(AccountRole.PARENT.name())) {
            return AccessScope.PARENT;
        }
        if (roles.contains(AccountRole.ADMIN.name()) || roles.contains(AccountRole.SALES_STAFF.name())) {
            return AccessScope.STAFF_ALL;
        }
        if (roles.contains(AccountRole.TOUR_OPERATOR_STAFF.name())) {
            return AccessScope.TOUR_OPERATOR_ASSIGNED;
        }
        if (roles.contains(AccountRole.TOUR_MANAGER.name())) {
            return AccessScope.TOUR_MANAGER;
        }
        if (roles.contains(AccountRole.TOUR_GUIDE.name())) {
            return AccessScope.TOUR_GUIDE;
        }
        if (roles.contains(AccountRole.TEACHER.name())) {
            return AccessScope.TEACHER;
        }
        if (roles.contains(AccountRole.SCHOOL_REPRESENTATIVE.name())) {
            return AccessScope.SCHOOL;
        }
        if (roles.stream().noneMatch(STAFF_ROLES::contains)) {
            return AccessScope.PARENT;
        }
        return AccessScope.STAFF_ALL;
    }
}

package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class MediaAccessPolicyService {
    private static final Set<String> UPLOAD_ROLES = Set.of("PARENT", "TEACHER", "TOUR_GUIDE");
    private static final Set<String> VIEW_ROLES = Set.of(
            "PARENT",
            "TEACHER",
            "TOUR_GUIDE",
            "TOUR_OPERATOR_STAFF",
            "TOUR_MANAGER",
            "OBSERVER",
            "ADMIN");
    private static final Set<String> MODERATION_ROLES = Set.of(
            "TOUR_GUIDE",
            "TOUR_OPERATOR_STAFF",
            "TOUR_MANAGER",
            "ADMIN");
    private static final Set<String> POLICY_DELETE_ROLES = Set.of("TOUR_MANAGER", "ADMIN");

    public void assertCanUploadAsAccompanyingParent(UUID actorId, UUID tourId) {
        requireContext(actorId, tourId);
    }

    public void assertCanUploadAsAccompanyingParent(
            UUID actorId,
            String actorRole,
            Set<String> authorities,
            UUID tourId) {
        requireContext(actorId, tourId);
        if (!hasAuthority(authorities, "MEDIA_UPLOAD")
                && !UPLOAD_ROLES.contains(normalizeRole(actorRole))
                && !hasAnyRole(authorities, UPLOAD_ROLES)) {
            throw new AppException("MED-009", "Actor is not allowed to upload tour media", HttpStatus.FORBIDDEN);
        }
    }

    public void assertCanViewTourMedia(UUID actorId, UUID tourId) {
        requireContext(actorId, tourId);
    }

    public void assertCanViewTourMedia(UUID actorId, Set<String> authorities, UUID tourId) {
        requireContext(actorId, tourId);
        if (!hasAuthority(authorities, "MEDIA_VIEW") && !hasAnyRole(authorities, VIEW_ROLES)) {
            throw new AppException("MED-009", "Actor is not allowed to view tour media", HttpStatus.FORBIDDEN);
        }
    }

    public void assertCanViewChildMedia(UUID actorId, UUID tourId, UUID studentId) {
        requireContext(actorId, tourId);
        if (studentId == null) {
            throw new AppException("MED-006", "studentId is required for My Child media filter", HttpStatus.BAD_REQUEST);
        }
    }

    public void assertCanViewChildMedia(UUID actorId, Set<String> authorities, UUID tourId, UUID studentId) {
        assertCanViewTourMedia(actorId, authorities, tourId);
        if (studentId == null) {
            throw new AppException("MED-006", "studentId is required for My Child media filter", HttpStatus.BAD_REQUEST);
        }
    }

    public void assertCanViewChildMedia(
            UUID actorId,
            Set<String> authorities,
            UUID tourId,
            UUID studentId,
            String studentName) {
        assertCanViewTourMedia(actorId, authorities, tourId);
        if (studentId == null && !StringUtils.hasText(studentName)) {
            throw new AppException("MED-006", "studentId or studentName is required for My Child media filter", HttpStatus.BAD_REQUEST);
        }
    }

    public void assertCanModerate(UUID actorId) {
        if (actorId == null) {
            throw new AppException("MED-001", "Authenticated actor is required", HttpStatus.UNAUTHORIZED);
        }
    }

    public void assertCanModerate(UUID actorId, Set<String> authorities) {
        requireActor(actorId);
        if (!hasAuthority(authorities, "MEDIA_MODERATE") && !hasAnyRole(authorities, MODERATION_ROLES)) {
            throw new AppException("MED-011", "Actor is not allowed to moderate tour media", HttpStatus.FORBIDDEN);
        }
    }

    public void assertCanHideByPolicy(UUID actorId, Set<String> authorities) {
        assertCanModerate(actorId, authorities);
    }

    public void assertCanDeleteByPolicy(UUID actorId, Set<String> authorities) {
        requireActor(actorId);
        if (!hasAuthority(authorities, "DATA_RETENTION_MANAGE") && !hasAnyRole(authorities, POLICY_DELETE_ROLES)) {
            throw new AppException("MED-017", "Actor is not allowed to delete media by policy", HttpStatus.FORBIDDEN);
        }
    }

    private void requireContext(UUID actorId, UUID tourId) {
        requireActor(actorId);
        if (tourId == null) {
            throw new AppException("MED-002", "tourId is required", HttpStatus.BAD_REQUEST);
        }
    }

    private void requireActor(UUID actorId) {
        if (actorId == null) {
            throw new AppException("MED-001", "Authenticated actor is required", HttpStatus.UNAUTHORIZED);
        }
    }

    private boolean hasAuthority(Set<String> authorities, String requiredAuthority) {
        return safeAuthorities(authorities).contains(requiredAuthority);
    }

    private boolean hasAnyRole(Set<String> authorities, Set<String> allowedRoles) {
        return safeAuthorities(authorities).stream()
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> normalizeRole(authority.substring("ROLE_".length())))
                .anyMatch(allowedRoles::contains);
    }

    private Set<String> safeAuthorities(Set<String> authorities) {
        return authorities == null ? Collections.emptySet() : authorities;
    }

    private String normalizeRole(String role) {
        if (role == null) {
            return "";
        }
        return role.replace("[", "")
                .replace("]", "")
                .trim()
                .toUpperCase(Locale.ROOT);
    }
}

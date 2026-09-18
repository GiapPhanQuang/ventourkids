package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.TourMedia;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

/**
 * Media access checks against RBAC permission authorities only (roles.permissions jsonb),
 * plus school-scoped ownership for school representatives.
 */
@Service
public class MediaAccessPolicyService {

    private final SchoolTourAccessService schoolTourAccessService;

    public MediaAccessPolicyService(SchoolTourAccessService schoolTourAccessService) {
        this.schoolTourAccessService = schoolTourAccessService;
    }

    public void assertCanUploadAsAccompanyingParent(UUID actorId, UUID tourId) {
        requireContext(actorId, tourId);
    }

    public void assertCanUploadAsAccompanyingParent(
            UUID actorId,
            String actorRole,
            Set<String> authorities,
            UUID tourId) {
        requireContext(actorId, tourId);
        if (!hasAuthority(authorities, "MEDIA_UPLOAD")) {
            throw new AppException("MED-009", "Actor is not allowed to upload tour media", HttpStatus.FORBIDDEN);
        }
    }

    public void assertCanViewTourMedia(UUID actorId, UUID tourId) {
        requireContext(actorId, tourId);
        schoolTourAccessService.assertTourAccessibleIfSchoolRep(actorId, tourId);
    }

    public void assertCanViewTourMedia(UUID actorId, Set<String> authorities, UUID tourId) {
        requireContext(actorId, tourId);
        // School reps observe their own school's tours by role + ownership (not MEDIA_VIEW alone).
        if (schoolTourAccessService.isSchoolRepresentative(actorId)) {
            schoolTourAccessService.assertTourAccessibleIfSchoolRep(actorId, tourId);
            return;
        }
        if (!hasAuthority(authorities, "MEDIA_VIEW")) {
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

    /**
     * Cho phép lọc media theo học sinh khi có {@code studentId} hoặc tên học sinh không rỗng.
     */
    public void assertCanViewChildMediaByIdOrName(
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

    /**
     * Ai được tìm media theo bất kỳ học sinh nào trong tour (giáo viên, HDV, điều hành, đại diện trường).
     * Phụ huynh không có quyền này nên chỉ tra cứu được con mình.
     */
    public boolean canSearchAllStudents(Set<String> authorities) {
        return hasAuthority(authorities, "MEDIA_SEARCH_ALL_STUDENTS");
    }

    public boolean canSearchAllStudents(UUID actorId, Set<String> authorities) {
        if (actorId != null && schoolTourAccessService.isSchoolRepresentative(actorId)) {
            return true;
        }
        return canSearchAllStudents(authorities);
    }

    public void assertCanModerate(UUID actorId) {
        if (actorId == null) {
            throw new AppException("MED-001", "Authenticated actor is required", HttpStatus.UNAUTHORIZED);
        }
    }

    public void assertCanModerate(UUID actorId, Set<String> authorities) {
        requireActor(actorId);
        if (!hasAuthority(authorities, "MEDIA_MODERATE")) {
            throw new AppException("MED-011", "Actor is not allowed to moderate tour media", HttpStatus.FORBIDDEN);
        }
    }

    public void assertCanManage(UUID actorId, Set<String> authorities) {
        requireActor(actorId);
        if (!hasAuthority(authorities, "MEDIA_MANAGE")) {
            throw new AppException("MED-028", "Actor is not allowed to manage media", HttpStatus.FORBIDDEN);
        }
    }

    public void assertCanHideByPolicy(UUID actorId, Set<String> authorities) {
        assertCanModerate(actorId, authorities);
    }

    public void assertCanDeleteByPolicy(UUID actorId, Set<String> authorities) {
        requireActor(actorId);
        if (!hasAuthority(authorities, "DATA_RETENTION_MANAGE")) {
            throw new AppException("MED-017", "Actor is not allowed to delete media by policy", HttpStatus.FORBIDDEN);
        }
    }

    /** Admin ({@code MEDIA_MANAGE}) or the original uploader may delete non-deleted media. */
    public boolean canDeleteMedia(UUID actorId, Set<String> authorities, TourMedia media) {
        if (actorId == null || media == null || media.getStatus() == MediaStatus.DELETED) {
            return false;
        }
        if (hasAuthority(authorities, "MEDIA_MANAGE")) {
            return true;
        }
        return actorId.equals(media.getUploaderAccountId());
    }

    public void assertCanDeleteMedia(UUID actorId, Set<String> authorities, TourMedia media) {
        requireActor(actorId);
        if (!canDeleteMedia(actorId, authorities, media)) {
            throw new AppException("MED-029", "Actor is not allowed to delete this media", HttpStatus.FORBIDDEN);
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

    private Set<String> safeAuthorities(Set<String> authorities) {
        return authorities == null ? Collections.emptySet() : authorities;
    }
}

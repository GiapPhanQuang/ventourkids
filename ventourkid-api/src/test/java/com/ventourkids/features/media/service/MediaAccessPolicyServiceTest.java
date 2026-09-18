package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaAccessPolicyServiceTest {
    @Mock
    private SchoolTourAccessService schoolTourAccessService;

    @InjectMocks
    private MediaAccessPolicyService service;

    @Test
    void uploadAllowsExplicitMediaUploadAuthority() {
        assertThatCode(() -> service.assertCanUploadAsAccompanyingParent(
                UUID.randomUUID(),
                "OBSERVER",
                Set.of("MEDIA_UPLOAD"),
                UUID.randomUUID()))
                .doesNotThrowAnyException();
    }

    @Test
    void uploadAllowsParentWhenMediaUploadAuthorityGranted() {
        assertThatCode(() -> service.assertCanUploadAsAccompanyingParent(
                UUID.randomUUID(),
                "PARENT",
                Set.of("MEDIA_UPLOAD", "MEDIA_VIEW"),
                UUID.randomUUID()))
                .doesNotThrowAnyException();
    }

    @Test
    void uploadRejectsActorWithoutUploadAuthorityEvenWithParentRole() {
        assertThatThrownBy(() -> service.assertCanUploadAsAccompanyingParent(
                UUID.randomUUID(),
                "PARENT",
                Set.of(),
                UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void uploadRejectsActorWithoutUploadAuthority() {
        assertThatThrownBy(() -> service.assertCanUploadAsAccompanyingParent(
                UUID.randomUUID(),
                "OBSERVER",
                Set.of("ROLE_OBSERVER"),
                UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void childMediaRequiresStudentIdOrStudentName() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        Set<String> authorities = Set.of("MEDIA_VIEW");
        UUID studentId = null;
        String blankStudentName = " ";

        assertThatThrownBy(() -> service.assertCanViewChildMediaByIdOrName(
                actorId,
                authorities,
                tourId,
                studentId,
                blankStudentName))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void childMediaAllowsStudentNameBoundaryWhenStudentIdMissing() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        Set<String> authorities = Set.of("MEDIA_VIEW");
        UUID studentId = null;
        String studentName = "A";

        assertThatCode(() -> service.assertCanViewChildMediaByIdOrName(
                actorId,
                authorities,
                tourId,
                studentId,
                studentName))
                .doesNotThrowAnyException();
    }

    @Test
    void viewTourMediaRejectsMissingMediaViewAuthority() {
        assertThatThrownBy(() -> service.assertCanViewTourMedia(
                UUID.randomUUID(),
                Set.of("MEDIA_UPLOAD"),
                UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void viewTourMediaAllowsSchoolRepWithoutMediaViewWhenSchoolOwnsTour() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        when(schoolTourAccessService.isSchoolRepresentative(actorId)).thenReturn(true);

        assertThatCode(() -> service.assertCanViewTourMedia(actorId, Set.of(), tourId))
                .doesNotThrowAnyException();
        verify(schoolTourAccessService).assertTourAccessibleIfSchoolRep(actorId, tourId);
    }

    @Test
    void viewTourMediaEnforcesSchoolOwnershipWhenSchoolRep() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        when(schoolTourAccessService.isSchoolRepresentative(actorId)).thenReturn(true);
        doThrow(new AppException("SCHOOL_TOUR_FORBIDDEN", "denied", HttpStatus.FORBIDDEN))
                .when(schoolTourAccessService)
                .assertTourAccessibleIfSchoolRep(actorId, tourId);

        assertThatThrownBy(() -> service.assertCanViewTourMedia(actorId, Set.of("MEDIA_VIEW"), tourId))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(schoolTourAccessService).assertTourAccessibleIfSchoolRep(actorId, tourId);
    }

    @Test
    void viewTourMediaAllowsWhenSchoolCheckPasses() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        assertThatCode(() -> service.assertCanViewTourMedia(actorId, Set.of("MEDIA_VIEW"), tourId))
                .doesNotThrowAnyException();
    }

    @Test
    void deleteByPolicyAllowsDataRetentionManageAndRejectsWithoutIt() {
        assertThatCode(() -> service.assertCanDeleteByPolicy(
                UUID.randomUUID(),
                Set.of("DATA_RETENTION_MANAGE")))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> service.assertCanDeleteByPolicy(
                UUID.randomUUID(),
                Set.of("ROLE_ADMIN")))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }
}

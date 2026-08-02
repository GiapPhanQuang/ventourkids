package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaAccessPolicyServiceTest {
    private final MediaAccessPolicyService service = new MediaAccessPolicyService();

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
        assertThatThrownBy(() -> service.assertCanViewChildMedia(
                UUID.randomUUID(),
                Set.of("MEDIA_VIEW"),
                UUID.randomUUID(),
                null,
                " "))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void childMediaAllowsStudentNameBoundaryWhenStudentIdMissing() {
        assertThatCode(() -> service.assertCanViewChildMedia(
                UUID.randomUUID(),
                Set.of("MEDIA_VIEW"),
                UUID.randomUUID(),
                null,
                "A"))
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

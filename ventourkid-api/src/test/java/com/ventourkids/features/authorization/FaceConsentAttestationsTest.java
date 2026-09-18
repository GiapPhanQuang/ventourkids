package com.ventourkids.features.authorization;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.ventourkids.common.exception.AppException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FaceConsentAttestationsTest {

    @Test
    void declineDoesNotRequireAttestations() {
        assertThatCode(() -> FaceConsentAttestations.requireWhenGrantingFace(false, null, null, null))
                .doesNotThrowAnyException();
    }

    @Test
    void grantRequiresAllAttestations() {
        assertThatThrownBy(() -> FaceConsentAttestations.requireWhenGrantingFace(true, true, true, false))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatCode(() -> FaceConsentAttestations.requireWhenGrantingFace(true, true, true, true))
                .doesNotThrowAnyException();
    }
}

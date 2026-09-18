package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.parent.dto.ParentFaceAuthorizationRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class ParentChildServiceTripLinkHardeningTest {

    @InjectMocks
    private ParentChildService parentChildService;

    @Test
    void authorizeFaceAttendanceRequiresOtp() {
        ParentFaceAuthorizationRequest request = new ParentFaceAuthorizationRequest(
                UUID.randomUUID(), true, "note", null);
        assertThatThrownBy(() -> parentChildService.authorizeFaceAttendance(
                UUID.randomUUID(), UUID.randomUUID(), request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> {
                    assertThat(((AppException) error).getCode()).isEqualTo("PAR_FACE_AUTHZ_OTP_REQUIRED");
                    assertThat(((AppException) error).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }
}

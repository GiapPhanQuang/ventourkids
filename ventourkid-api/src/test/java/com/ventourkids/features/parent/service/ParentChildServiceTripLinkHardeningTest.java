package com.ventourkids.features.parent.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.parent.dto.CreateParentTripLinkRequest;
import com.ventourkids.features.parent.dto.LinkChildByFaceRequest;
import com.ventourkids.features.parent.dto.LinkChildDetailsRequest;
import com.ventourkids.features.parent.dto.LinkChildRequest;
import com.ventourkids.features.parent.dto.ParentFaceAuthorizationRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class ParentChildServiceTripLinkHardeningTest {

    @InjectMocks
    private ParentChildService parentChildService;

    @Test
    void createParentTripLinkRequiresOtpFlow() {
        CreateParentTripLinkRequest request = new CreateParentTripLinkRequest(
                UUID.randomUUID(), UUID.randomUUID(), null, null, null, null);
        assertThatThrownBy(() -> parentChildService.createParentTripLink(UUID.randomUUID(), request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> {
                    AppException app = (AppException) error;
                    assertThat(app.getCode()).isEqualTo("PAR_TRIP_LINK_OTP_REQUIRED");
                    assertThat(app.getStatus()).isEqualTo(HttpStatus.GONE);
                });
    }

    @Test
    void linkChildByStudentIdRequiresOtpFlow() {
        assertThatThrownBy(() -> parentChildService.linkChildByStudentId(
                UUID.randomUUID(), UUID.randomUUID(), new LinkChildDetailsRequest(null, null, null, null)))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getCode())
                        .isEqualTo("PAR_TRIP_LINK_OTP_REQUIRED"));
    }

    @Test
    void linkChildIdentifierIsDeprecated() {
        LinkChildRequest request = new LinkChildRequest(
                "HS001", "Nguyen Van A", LocalDate.of(2015, 1, 1), "SCH");
        assertThatThrownBy(() -> parentChildService.linkChild(UUID.randomUUID(), request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getCode())
                        .isEqualTo("PAR_CHILD_LINK_DEPRECATED"));
    }

    @Test
    void linkChildByFaceIsDeprecated() {
        LinkChildByFaceRequest request = new LinkChildByFaceRequest(
                "SCH", List.of(0.1d, 0.2d), null, null, null);
        assertThatThrownBy(() -> parentChildService.linkChildByFace(UUID.randomUUID(), request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getCode())
                        .isEqualTo("PAR_CHILD_LINK_DEPRECATED"));
    }

    @Test
    void authorizeFaceAttendanceRequiresOtp() {
        ParentFaceAuthorizationRequest request = new ParentFaceAuthorizationRequest(
                UUID.randomUUID(), true, "note", null);
        assertThatThrownBy(() -> parentChildService.authorizeFaceAttendance(
                UUID.randomUUID(), UUID.randomUUID(), request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getCode())
                        .isEqualTo("PAR_FACE_AUTHZ_OTP_REQUIRED"));
    }
}

package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;

/** Parent trip consent: face opt-in + mandatory tour terms acknowledgment. */
public record ParentTripConsentRequest(
        @NotNull UUID operationPlanId,
        @NotBlank String noticeVersion,
        @NotBlank String otpCode,
        /** Opt-in scopes — must include FACE_ATTENDANCE only. */
        @NotNull Map<String, Boolean> scopes,
        /** Parent must accept mandatory GPS / media / livestream tour terms. */
        @NotNull Boolean acceptedMandatoryTerms,
        /** Required when FACE_ATTENDANCE is granted. */
        Boolean attestedLegalGuardian,
        Boolean attestedReadFaceNotice,
        Boolean attestedChildAssentIfAge7Plus) {}

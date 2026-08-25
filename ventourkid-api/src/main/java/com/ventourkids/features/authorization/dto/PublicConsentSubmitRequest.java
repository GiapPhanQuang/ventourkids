package com.ventourkids.features.authorization.dto;

import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record PublicConsentSubmitRequest(
        /** Opt-in scopes — must include FACE_ATTENDANCE only. */
        @NotNull Map<String, Boolean> scopes,
        /** Parent must accept mandatory GPS / media / livestream tour terms. */
        @NotNull Boolean acceptedMandatoryTerms) {}

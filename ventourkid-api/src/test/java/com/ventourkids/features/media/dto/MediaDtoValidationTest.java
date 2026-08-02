package com.ventourkids.features.media.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class MediaDtoValidationTest {
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void moderateAcceptsApproveWithoutReason() {
        ModerateMediaRequest request = new ModerateMediaRequest("APPROVE", null);

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void moderateAcceptsRejectWithFiveHundredCharacterReasonBoundary() {
        ModerateMediaRequest request = new ModerateMediaRequest("REJECT", "x".repeat(500));

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void moderateRejectsUnsupportedDecisionAndLongReason() {
        ModerateMediaRequest request = new ModerateMediaRequest("HOLD", "x".repeat(501));

        assertThat(violatedProperties(request)).containsExactlyInAnyOrder("decision", "reason");
    }

    @Test
    void policyActionRequiresNonBlankReasonAndRejectsLongReason() {
        PolicyMediaActionRequest blank = new PolicyMediaActionRequest(" ");
        PolicyMediaActionRequest tooLong = new PolicyMediaActionRequest("x".repeat(501));

        assertThat(violatedProperties(blank)).containsExactlyInAnyOrder("reason");
        assertThat(violatedProperties(tooLong)).containsExactlyInAnyOrder("reason");
    }

    @Test
    void policyActionAcceptsFiveHundredCharacterReasonBoundary() {
        PolicyMediaActionRequest request = new PolicyMediaActionRequest("x".repeat(500));

        assertThat(validator.validate(request)).isEmpty();
    }

    private Set<String> violatedProperties(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }
}

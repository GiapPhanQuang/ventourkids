package com.ventourkids.features.booking.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CreateProposalRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void depositPercent_mustBeGreaterThanZeroAndAtMostOneHundred() {
        assertThat(depositViolations("-1")).isNotEmpty();
        assertThat(depositViolations("0")).isNotEmpty();
        assertThat(depositViolations("100.01")).isNotEmpty();
        assertThat(depositViolations("0.01")).isEmpty();
        assertThat(depositViolations("100")).isEmpty();
    }

    private Set<ConstraintViolation<CreateProposalRequest>> depositViolations(String percent) {
        CreateProposalRequest request = new CreateProposalRequest();
        request.setNumberOfStudents(1);
        request.setPricePerStudent(BigDecimal.ONE);
        request.setDepositPercent(new BigDecimal(percent));
        return validator.validateProperty(request, "depositPercent");
    }
}

package com.ventourkids.features.booking.dto;

import com.ventourkids.management.activity.entity.ActivityKind;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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

    // Regression: BookingVersionServiceImpl từng âm thầm điền Instant.now() khi startDatetime null,
    // khiến checkpoint operation-plan seed từ đó có giờ giả (và xáo trộn thứ tự vì sortOrder không
    // được set). @Valid ở controller cascade xuống đây — item thiếu giờ phải bị chặn ngay từ validation.
    @Test
    void itineraryItem_missingStartDatetime_shouldFailValidation() {
        CreateProposalRequest request = baseRequest();
        CreateProposalRequest.ItineraryItem item = new CreateProposalRequest.ItineraryItem();
        item.setKind(ActivityKind.NORMAL);
        item.setActivityId(UUID.randomUUID());
        item.setStartDatetime(null);
        request.setItineraryItems(List.of(item));

        Set<ConstraintViolation<CreateProposalRequest>> violations = validator.validate(request);

        assertThat(violations)
                .anyMatch(v -> v.getPropertyPath().toString().equals("itineraryItems[0].startDatetime"));
    }

    @Test
    void itineraryItem_withStartDatetime_shouldPassValidation() {
        CreateProposalRequest request = baseRequest();
        CreateProposalRequest.ItineraryItem item = new CreateProposalRequest.ItineraryItem();
        item.setKind(ActivityKind.PICKUP);
        item.setStartDatetime(Instant.now());
        request.setItineraryItems(List.of(item));

        Set<ConstraintViolation<CreateProposalRequest>> violations = validator.validate(request);

        assertThat(violations).noneMatch(v -> v.getPropertyPath().toString().startsWith("itineraryItems"));
    }

    private CreateProposalRequest baseRequest() {
        CreateProposalRequest request = new CreateProposalRequest();
        request.setNumberOfStudents(1);
        request.setPricePerStudent(BigDecimal.TEN);
        request.setDepositPercent(BigDecimal.TEN);
        return request;
    }
}

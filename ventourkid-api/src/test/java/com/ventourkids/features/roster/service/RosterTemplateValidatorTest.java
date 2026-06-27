package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RosterTemplateValidatorTest {

    private final RosterTemplateValidator validator = new RosterTemplateValidator();

    @Test
    void validateAndMap_Success() {
        List<String> headers = Arrays.asList("Họ tên", "Lớp", "Ngày sinh", "Phone", "Mã HS");
        Map<Integer, String> mapped = validator.validateAndMap(headers);
        
        assertThat(mapped)
                .containsEntry(0, "fullName")
                .containsEntry(1, "className")
                .containsEntry(2, "dateOfBirth")
                .containsEntry(3, "parentPhone")
                .containsEntry(4, "studentCode");
    }

    @Test
    void validateAndMap_Empty_ThrowsException() {
        assertThatThrownBy(() -> validator.validateAndMap(Collections.emptyList()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("empty")
                .hasFieldOrPropertyWithValue("code", RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
    }

    @Test
    void validateAndMap_MissingRequired_ThrowsException() {
        // Missing parentPhone
        List<String> headers = Arrays.asList("Họ tên", "Lớp", "Ngày sinh");
        
        assertThatThrownBy(() -> validator.validateAndMap(headers))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("missing required columns")
                .hasFieldOrPropertyWithValue("code", RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
    }
}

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
        List<String> headers = Arrays.asList("Ho ten", "Lop", "Ngay sinh", "Phone", "Ma HS",
                "Ma dinh danh", "Gioi tinh");
        Map<Integer, String> mapped = validator.validateAndMap(headers);

        assertThat(mapped)
                .containsEntry(0, "fullName")
                .containsEntry(1, "className")
                .containsEntry(2, "dateOfBirth")
                .containsEntry(3, "parentPhone")
                .containsEntry(4, "studentCode")
                .containsEntry(5, "identityNumber")
                .containsEntry(6, "gender");
    }

    @Test
    void validateAndMap_Empty_ThrowsException() {
        assertThatThrownBy(() -> validator.validateAndMap(Collections.emptyList()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("empty")
                .hasFieldOrPropertyWithValue("code", RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
    }

    // "Đ"/"đ" không tách được bằng Normalizer NFD (không phải base+dấu tổ hợp) — regression cho
    // header tiếng Việt thật (không phải bản ASCII đã gõ sẵn không dấu như test phía trên).
    @Test
    void validateAndMap_VietnameseHeadersWithDComVowel_Success() {
        List<String> headers = Arrays.asList("Họ tên", "Lớp", "Ngày sinh", "SĐT phụ huynh", "Mã HS",
                "Mã định danh", "Giới tính", "Tên phụ huynh", "Lưu ý đặc biệt");
        Map<Integer, String> mapped = validator.validateAndMap(headers);

        assertThat(mapped)
                .containsEntry(0, "fullName")
                .containsEntry(1, "className")
                .containsEntry(2, "dateOfBirth")
                .containsEntry(3, "parentPhone")
                .containsEntry(4, "studentCode")
                .containsEntry(5, "identityNumber")
                .containsEntry(6, "gender")
                .containsEntry(7, "parentName")
                .containsEntry(8, "notes");
    }

    @Test
    void validateAndMap_MissingRequired_ThrowsException() {
        List<String> headers = Arrays.asList("Ho ten", "Lop", "Ngay sinh");

        assertThatThrownBy(() -> validator.validateAndMap(headers))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("missing required columns")
                .hasFieldOrPropertyWithValue("code", RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
    }

    @Test
    void validateAndMap_RequiresIdentityNumber_RejectsVehicleOnlyExtras() {
        List<String> headers = Arrays.asList("Họ và tên HS", "Ngày sinh", "Lớp", "SĐT phụ huynh", "Xe");

        assertThatThrownBy(() -> validator.validateAndMap(headers))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("identityNumber");
    }

    @Test
    void validateAndMap_AcceptsIdentityWithSoXeLoaiXe() {
        List<String> headers = Arrays.asList(
                "Họ và tên HS", "Ngày sinh", "Lớp", "SĐT phụ huynh", "Mã định danh", "Số xe", "Loại Xe");
        Map<Integer, String> mapped = validator.validateAndMap(headers);

        assertThat(mapped)
                .containsEntry(0, "fullName")
                .containsEntry(1, "dateOfBirth")
                .containsEntry(2, "className")
                .containsEntry(3, "parentPhone")
                .containsEntry(4, "identityNumber")
                .containsEntry(5, "vehicleLabel")
                .containsEntry(6, "vehicleType");
    }

    @Test
    void mapKnownHeaders_ClassVehicleSheet() {
        List<String> headers = Arrays.asList("Lớp", "Số xe", "Loại phương tiện");
        Map<Integer, String> mapped = validator.mapKnownHeaders(headers);
        assertThat(mapped.values()).contains("className", "vehicleLabel", "vehicleType");
    }
}

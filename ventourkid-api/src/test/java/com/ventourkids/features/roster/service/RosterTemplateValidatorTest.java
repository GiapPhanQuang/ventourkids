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
        List<String> headers = Arrays.asList("Ho ten", "Lop", "Ngay sinh", "Phone", "Email", "Ma HS",
                "Ma dinh danh", "Gioi tinh");
        Map<Integer, String> mapped = validator.validateAndMap(headers);

        assertThat(mapped)
                .containsEntry(0, "fullName")
                .containsEntry(1, "className")
                .containsEntry(2, "dateOfBirth")
                .containsEntry(3, "parentPhone")
                .containsEntry(4, "parentEmail")
                .containsEntry(5, "studentCode")
                .containsEntry(6, "identityNumber")
                .containsEntry(7, "gender");
    }

    @Test
    void validateAndMap_Empty_ThrowsException() {
        assertThatThrownBy(() -> validator.validateAndMap(Collections.emptyList()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("trống")
                .hasFieldOrPropertyWithValue("code", RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
    }

    // "Đ"/"đ" không tách được bằng Normalizer NFD (không phải base+dấu tổ hợp) — regression cho
    // header tiếng Việt thật (không phải bản ASCII đã gõ sẵn không dấu như test phía trên).
    @Test
    void validateAndMap_VietnameseHeadersWithDComVowel_Success() {
        List<String> headers = Arrays.asList("Họ tên", "Lớp", "Ngày sinh", "SĐT phụ huynh", "Email", "Mã HS",
                "Mã định danh", "Giới tính", "Tên phụ huynh", "Lưu ý đặc biệt");
        Map<Integer, String> mapped = validator.validateAndMap(headers);

        assertThat(mapped)
                .containsEntry(0, "fullName")
                .containsEntry(1, "className")
                .containsEntry(2, "dateOfBirth")
                .containsEntry(3, "parentPhone")
                .containsEntry(4, "parentEmail")
                .containsEntry(5, "studentCode")
                .containsEntry(6, "identityNumber")
                .containsEntry(7, "gender")
                .containsEntry(8, "parentName")
                .containsEntry(9, "notes");
    }

    @Test
    void validateAndMap_MissingRequired_ThrowsException() {
        List<String> headers = Arrays.asList("Ho ten", "Lop", "Ngay sinh");

        assertThatThrownBy(() -> validator.validateAndMap(headers))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("thiếu các cột bắt buộc")
                .hasFieldOrPropertyWithValue("code", RosterErrorCode.ROSTER_TEMPLATE_MISMATCH.name());
    }

    @Test
    void validateAndMap_RequiresIdentityNumber_RejectsVehicleOnlyExtras() {
        List<String> headers = Arrays.asList("Họ và tên HS", "Ngày sinh", "Lớp", "SĐT phụ huynh", "Xe");

        assertThatThrownBy(() -> validator.validateAndMap(headers))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("thiếu các cột bắt buộc")
                .hasMessageContaining("identityNumber");
    }

    @Test
    void validateAndMap_AcceptsIdentityWithSoXeLoaiXe() {
        List<String> headers = Arrays.asList(
                "Họ và tên HS", "Ngày sinh", "Lớp", "SĐT phụ huynh", "Email", "Mã định danh", "Số xe", "Loại Xe");
        Map<Integer, String> mapped = validator.validateAndMap(headers);

        assertThat(mapped)
                .containsEntry(0, "fullName")
                .containsEntry(1, "dateOfBirth")
                .containsEntry(2, "className")
                .containsEntry(3, "parentPhone")
                .containsEntry(4, "parentEmail")
                .containsEntry(5, "identityNumber")
                .containsEntry(6, "vehicleLabel")
                .containsEntry(7, "vehicleType");
    }

    @Test
    void mapKnownHeaders_ClassVehicleSheet() {
        List<String> headers = Arrays.asList("Lớp", "Số xe", "Loại phương tiện");
        Map<Integer, String> mapped = validator.mapKnownHeaders(headers);
        assertThat(mapped.values()).contains("className", "vehicleLabel", "vehicleType");
    }
}

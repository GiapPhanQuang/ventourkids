package com.ventourkids.features.identity.service;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolStatus;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolCandidate;
import com.ventourkids.features.identity.service.SchoolDedupeService.SchoolDuplicateMatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SchoolDedupeServiceTest {

    @Mock
    private SchoolRepository schoolRepository;

    @InjectMocks
    private SchoolDedupeService service;

    @Test
    void normalizeName_stripsAccentsAndSchoolStopwords() {
        assertThat(SchoolDedupeService.normalizeName("Trường THCS Ứng Hòe"))
                .isEqualTo("ung hoe");
        assertThat(SchoolDedupeService.normalizeName("THCS Ung Hoe"))
                .isEqualTo("ung hoe");
    }

    @Test
    void phoneDigits_normalizesVietnamFormats() {
        assertThat(SchoolDedupeService.phoneDigits("0987654321")).isEqualTo("84987654321");
        assertThat(SchoolDedupeService.phoneDigits("+84 987 654 321")).isEqualTo("84987654321");
        assertThat(SchoolDedupeService.phoneDigits("0241234567")).isEqualTo("84241234567");
    }

    @Test
    void findHardMatch_bySamePhone() {
        School existing = school("THCS A", "Đường 1", "0987654321", null, null);
        when(schoolRepository.findTop20ByNameUnaccent(anyString())).thenReturn(List.of());
        when(schoolRepository.findTop20ByPhoneDigitsContaining("987654321")).thenReturn(List.of(existing));

        List<SchoolDuplicateMatch> matches = service.findMatches(
                new SchoolCandidate("Trường khác", "Đường khác", "0987 654 321", null, null));

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).matchStrength()).isEqualTo(SchoolDedupeService.STRENGTH_HARD);
        assertThat(matches.get(0).reason()).contains("điện thoại");
    }

    @Test
    void findHardMatch_byNormalizedName() {
        School existing = school("Trường THCS Ứng Hòe", "Hà Nội", "0241111111", null, null);
        when(schoolRepository.findTop20ByNameUnaccent(anyString())).thenReturn(List.of(existing));
        when(schoolRepository.findTop20ByPhoneDigitsContaining(anyString())).thenReturn(List.of());

        List<SchoolDuplicateMatch> matches = service.findMatches(
                new SchoolCandidate("THCS Ung Hoe", "Địa chỉ khác", "0242222222", null, null));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(SchoolDedupeService.STRENGTH_HARD);
        assertThat(matches.get(0).reason()).contains("tên");
    }

    @Test
    void softMatch_whenSamePlaceNameButDifferentSchoolLevel() {
        School existing = school("THCS Ứng Hòe", "Vĩnh Lại, Hải Phòng", "0241111111", null, null);
        when(schoolRepository.findTop20ByNameUnaccent(anyString())).thenReturn(List.of(existing));
        when(schoolRepository.findTop20ByPhoneDigitsContaining(anyString())).thenReturn(List.of());

        List<SchoolDuplicateMatch> matches = service.findMatches(
                new SchoolCandidate("Tiểu học Ứng Hòe", "Ứng Hòe, Vĩnh Lại, Hải Phòng", "0382458795", null, null));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(SchoolDedupeService.STRENGTH_SOFT);
        assertThat(matches.get(0).reason()).containsIgnoringCase("cấp học");
        assertThat(service.findHardMatch(
                new SchoolCandidate("Tiểu học Ứng Hòe", "Ứng Hòe, Vĩnh Lại, Hải Phòng", "0382458795", null, null)))
                .isEmpty();
    }

    @Test
    void detectLevel_recognizesCommonVietnameseSchoolTypes() {
        assertThat(SchoolDedupeService.detectLevel("Tiểu học Ứng Hòe"))
                .isEqualTo(SchoolDedupeService.SchoolLevel.PRIMARY);
        assertThat(SchoolDedupeService.detectLevel("THCS Ứng Hòe"))
                .isEqualTo(SchoolDedupeService.SchoolLevel.LOWER_SECONDARY);
        assertThat(SchoolDedupeService.detectLevel("THPT Lê Hồng Phong"))
                .isEqualTo(SchoolDedupeService.SchoolLevel.UPPER_SECONDARY);
        assertThat(SchoolDedupeService.levelsConflict(
                SchoolDedupeService.SchoolLevel.PRIMARY,
                SchoolDedupeService.SchoolLevel.LOWER_SECONDARY)).isTrue();
        assertThat(SchoolDedupeService.levelsConflict(
                SchoolDedupeService.SchoolLevel.LOWER_SECONDARY,
                SchoolDedupeService.SchoolLevel.LOWER_SECONDARY)).isFalse();
    }

    @Test
    void findHardMatch_byNearbyCoordsAndSimilarName() {
        School existing = school("THCS Nguyen Du Q1", "Q1", "0243333333", 10.7769, 106.7009);
        when(schoolRepository.findTop20ByNameUnaccent(anyString())).thenReturn(List.of(existing));
        when(schoolRepository.findTop20ByPhoneDigitsContaining(anyString())).thenReturn(List.of());
        when(schoolRepository.findNear(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(existing));

        List<SchoolDuplicateMatch> matches = service.findMatches(
                new SchoolCandidate("THCS Nguyen Du", "Q.1 TP.HCM", "0244444444", 10.7770, 106.7010));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(SchoolDedupeService.STRENGTH_HARD);
        assertThat(matches.get(0).reason()).containsIgnoringCase("bản đồ");
    }

    @Test
    void softMatch_whenNameSimilarButNotHard() {
        School existing = school("THCS Nguyen Trai Ha Noi", "Ba Dinh", "0245555555", null, null);
        when(schoolRepository.findTop20ByNameUnaccent(anyString())).thenReturn(List.of(existing));
        when(schoolRepository.findTop20ByPhoneDigitsContaining(anyString())).thenReturn(List.of());

        List<SchoolDuplicateMatch> matches = service.findMatches(
                new SchoolCandidate("THCS Nguyen Trai", "Cau Giay", "0246666666", null, null));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(SchoolDedupeService.STRENGTH_SOFT);
    }

    private static School school(String name, String address, String phone, Double lat, Double lng) {
        School school = new School();
        school.setId(UUID.randomUUID());
        school.setName(name);
        school.setAddressLine(address);
        school.setPhone(phone);
        school.setLatitude(lat);
        school.setLongitude(lng);
        school.setStatus(SchoolStatus.ACTIVE);
        return school;
    }
}

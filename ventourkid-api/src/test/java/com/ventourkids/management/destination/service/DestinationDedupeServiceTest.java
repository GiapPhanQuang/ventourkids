package com.ventourkids.management.destination.service;

import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.repository.DestinationRepository;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationCandidate;
import com.ventourkids.management.destination.service.DestinationDedupeService.DestinationDuplicateMatch;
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
class DestinationDedupeServiceTest {

    @Mock
    private DestinationRepository destinationRepository;

    @InjectMocks
    private DestinationDedupeService service;

    @Test
    void samePhone_doesNotHardBlockDifferentDestinationName() {
        Destination existing = destination("Bao tang A", "Duong 1", "0987654321", null, null);
        when(destinationRepository.findByNormalizedNameLike(anyString())).thenReturn(List.of());

        List<DestinationDuplicateMatch> matches = service.findMatches(
                new DestinationCandidate("Ten khac", "Dia chi khac", "0987 654 321", null, null));

        assertThat(matches).isEmpty();
    }

    @Test
    void findHardMatch_byNormalizedName() {
        Destination existing = destination("Bảo tàng Dân tộc học", "Ha Noi", "0241111111", null, null);
        when(destinationRepository.findByNormalizedNameLike(anyString())).thenReturn(List.of(existing));

        List<DestinationDuplicateMatch> matches = service.findMatches(
                new DestinationCandidate("Bao tang Dan toc hoc", "Dia chi khac", "0242222222", null, null));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(DestinationDedupeService.STRENGTH_HARD);
        assertThat(matches.get(0).reason()).contains("tên");
    }

    @Test
    void findHardMatch_conSonHyphenVsSpace() {
        Destination existing = destination(
                "Côn Sơn-Kiếp Bạc",
                "Côn Sơn-Kiếp Bạc, Phường Trần Hưng Đạo, Thành phố Hải Phòng",
                null,
                21.1443745,
                106.3354348);
        when(destinationRepository.findByNormalizedNameLike(anyString())).thenReturn(List.of(existing));
        when(destinationRepository.findNear(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(existing));

        List<DestinationDuplicateMatch> matches = service.findMatches(new DestinationCandidate(
                "Côn Sơn Kiếp Bạc",
                "Phường Trần Hưng Đạo, Thành phố Hải Phòng, Việt Nam",
                null,
                21.1492542,
                106.3829923));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(DestinationDedupeService.STRENGTH_HARD);
        assertThat(matches.get(0).reason()).contains("tên");
    }

    @Test
    void normalizeName_treatsHyphenAndSpaceEqually() {
        assertThat(DestinationDedupeService.normalizeName("Côn Sơn-Kiếp Bạc"))
                .isEqualTo(DestinationDedupeService.normalizeName("Côn Sơn Kiếp Bạc"));
    }

    @Test
    void findHardMatch_byGeoDistanceUnderRadius() {
        Destination existing = destination("Bao tang Nguyen Du", "Q1", "0243333333", 10.7769, 106.7009);
        when(destinationRepository.findByNormalizedNameLike(anyString())).thenReturn(List.of(existing));
        when(destinationRepository.findNear(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(existing));

        List<DestinationDuplicateMatch> matches = service.findMatches(
                new DestinationCandidate("Ten hoan toan khac", "Q.1 TP.HCM", "0244444444", 10.7770, 106.7010));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(DestinationDedupeService.STRENGTH_HARD);
        assertThat(matches.get(0).reason()).containsIgnoringCase("bản đồ");
        assertThat(matches.get(0).distanceMeters()).isLessThan(DestinationDedupeService.DUPLICATE_RADIUS_METERS);
    }

    @Test
    void excludesSelfOnUpdate() {
        UUID selfId = UUID.randomUUID();
        Destination existing = destination("Bao tang A", "Ha Noi", "0245555555", 21.0285, 105.8542);
        existing.setId(selfId);
        when(destinationRepository.findByNormalizedNameLike(anyString())).thenReturn(List.of(existing));
        when(destinationRepository.findNear(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(List.of(existing));

        List<DestinationDuplicateMatch> matches = service.findMatches(
                new DestinationCandidate("Bao tang A", "Ha Noi", "0245555555", 21.0285, 105.8542),
                selfId);

        assertThat(matches).isEmpty();
    }

    @Test
    void softMatch_whenNameSimilarButNotHard() {
        Destination existing = destination("Bao tang Lich su Quan su Viet Nam", "Ba Dinh", "0246666666", null, null);
        when(destinationRepository.findByNormalizedNameLike(anyString())).thenReturn(List.of(existing));

        List<DestinationDuplicateMatch> matches = service.findMatches(
                new DestinationCandidate("Bao tang Lich su Quan su", "Cau Giay", "0247777777", null, null));

        assertThat(matches).isNotEmpty();
        assertThat(matches.get(0).matchStrength()).isEqualTo(DestinationDedupeService.STRENGTH_SOFT);
    }

    private static Destination destination(String name, String address, String phone, Double lat, Double lng) {
        Destination destination = new Destination();
        destination.setId(UUID.randomUUID());
        destination.setName(name);
        destination.setAddress(address);
        destination.setPhone(phone);
        destination.setLatitude(lat);
        destination.setLongitude(lng);
        destination.setStatus(DestinationStatus.ACTIVE);
        return destination;
    }
}

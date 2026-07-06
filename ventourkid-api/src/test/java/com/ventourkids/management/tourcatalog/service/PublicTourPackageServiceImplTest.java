package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageTagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-TOURPACKAGE-TDD-001 (PKG-TC-006/007). Oracle: BR-04 and
 * BR-54 (verified directly in business_rule.md) — public reads are
 * PUBLISHED-only via the repository query shape; a non-PUBLISHED package is
 * indistinguishable from a missing one.
 */
@ExtendWith(MockitoExtension.class)
class PublicTourPackageServiceImplTest {

    private static final UUID PACKAGE_ID = UUID.randomUUID();

    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private TourPackageItineraryItemRepository itineraryItemRepository;
    @Mock
    private TourPackageTagRepository tourPackageTagRepository;

    private PublicTourPackageService publicTourPackageService;

    @BeforeEach
    void setUp() {
        publicTourPackageService = new PublicTourPackageServiceImpl(tourPackageRepository, itineraryItemRepository,
                tourPackageTagRepository);
        lenient().when(itineraryItemRepository.findByTourPackage_IdOrderByStartTimeAsc(any())).thenReturn(List.of());
        lenient().when(tourPackageTagRepository.findByTourPackage_Id(any())).thenReturn(List.of());
    }

    private TourPackage makePublished(String name, BigDecimal basePrice) {
        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(UUID.randomUUID());
        tourPackage.setName(name);
        tourPackage.setTargetGrade("Khối 4 - 5");
        tourPackage.setBasePrice(basePrice);
        tourPackage.setStatus(TourPackageStatus.PUBLISHED); // FX-204
        tourPackage.setCreatedByStaffProfileId(UUID.randomUUID());
        return tourPackage;
    }

    // PKG-TC-006 — Oracle: BR-04/BR-54. The service must ask the repository for
    // PUBLISHED rows only (query-level invariant), never findAll()-then-filter.
    @Test
    void searchPublic_shouldQueryPublishedOnly_neverFindAll() {
        when(tourPackageRepository.findByStatusOrderByNameAsc(TourPackageStatus.PUBLISHED))
                .thenReturn(List.of(makePublished("Khám phá Bảo tàng & Làng nghề", new BigDecimal("850000"))));

        List<PublicTourPackageResponse> responses = publicTourPackageService.searchPublic(
                null, null, null, null, null, null, null);

        assertThat(responses).hasSize(1);
        verify(tourPackageRepository).findByStatusOrderByNameAsc(TourPackageStatus.PUBLISHED);
        verify(tourPackageRepository, org.mockito.Mockito.never()).findAll();
        verify(tourPackageRepository, org.mockito.Mockito.never()).findAllByOrderByNameAsc();
    }

    // PKG-TC-006 (filters) — convenience filters narrow the PUBLISHED-only list
    @Test
    void searchPublic_withPriceRange_shouldNarrowResults() {
        when(tourPackageRepository.findByStatusOrderByNameAsc(TourPackageStatus.PUBLISHED))
                .thenReturn(List.of(
                        makePublished("Gói rẻ", new BigDecimal("500000")),
                        makePublished("Gói vừa", new BigDecimal("850000")),
                        makePublished("Gói đắt", new BigDecimal("2000000"))));

        List<PublicTourPackageResponse> responses = publicTourPackageService.searchPublic(
                null, null, null, null, new BigDecimal("600000"), new BigDecimal("1000000"), null);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).name()).isEqualTo("Gói vừa");
    }

    // PKG-TC-007 — Oracle: KTBMS-TOURPACKAGE-EDS-001 §9.3. findByIdAndStatus makes
    // DRAFT (existing!) and truly-missing ids produce the IDENTICAL 404 — no
    // existence leak toward guests.
    @Test
    void findPublicById_draftPackage_shouldThrowSameNotFoundAsMissing() {
        // The package EXISTS as DRAFT — but the PUBLISHED-scoped lookup sees nothing.
        when(tourPackageRepository.findByIdAndStatus(PACKAGE_ID, TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.empty());

        AppException draftException = assertThrows(AppException.class,
                () -> publicTourPackageService.findPublicById(PACKAGE_ID));

        UUID trulyMissingId = UUID.randomUUID();
        when(tourPackageRepository.findByIdAndStatus(trulyMissingId, TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.empty());
        AppException missingException = assertThrows(AppException.class,
                () -> publicTourPackageService.findPublicById(trulyMissingId));

        // Identical code, message and HTTP status — indistinguishable by a client.
        assertThat(draftException.getCode()).isEqualTo("PKG_TOURPACKAGE_NOT_FOUND");
        assertThat(draftException.getCode()).isEqualTo(missingException.getCode());
        assertThat(draftException.getMessage()).isEqualTo(missingException.getMessage());
        assertThat(draftException.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(missingException.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // Public payload shape — Oracle: ADR-09 §AI Prompt Constraint (no internal fields)
    @Test
    void findPublicById_published_shouldReturnPublicPayload() {
        TourPackage published = makePublished("Khám phá Bảo tàng & Làng nghề", new BigDecimal("850000"));
        when(tourPackageRepository.findByIdAndStatus(published.getId(), TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.of(published));

        PublicTourPackageResponse response = publicTourPackageService.findPublicById(published.getId());

        assertThat(response.name()).isEqualTo("Khám phá Bảo tàng & Làng nghề");
        assertThat(response.basePrice()).isEqualByComparingTo("850000");
        // Record type itself guarantees absence of status/createdBy fields —
        // this assertion documents the intent.
        assertThat(response.getClass().getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("status", "createdByStaffProfileId", "updatedByStaffProfileId");
    }
}

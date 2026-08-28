package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.features.search.service.TourPackageSearchService;
import com.ventourkids.management.tourcatalog.dto.PublicTourPackageResponse;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageImage;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.repository.TourPackageImageRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalTime;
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
    private TourPackageImageRepository tourPackageImageRepository;
    @Mock
    private MediaStorageService mediaStorageService;
    @Mock
    private TourPackageSearchService tourPackageSearchService;

    private PublicTourPackageService publicTourPackageService;

    @BeforeEach
    void setUp() {
        publicTourPackageService = new PublicTourPackageServiceImpl(tourPackageRepository, itineraryItemRepository,
                tourPackageImageRepository, mediaStorageService, tourPackageSearchService);
        lenient().when(tourPackageSearchService.searchPublishedPackageIds(
                any(), any(), any(), any(), any(), any(), any(), any(Integer.class)))
                .thenReturn(null);
        lenient().when(itineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(any()))
                .thenReturn(List.of());
        lenient().when(tourPackageImageRepository.findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(any()))
                .thenReturn(List.of());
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

    private TourPackageImage makeImage(TourPackage tourPackage, boolean cover, int sortOrder) {
        UUID documentId = UUID.randomUUID();
        TourPackageImage image = new TourPackageImage();
        image.setId(UUID.randomUUID());
        image.setTourPackage(tourPackage);
        image.setDocumentMetadataId(documentId);
        image.setCaption("Ảnh " + sortOrder);
        image.setSortOrder(sortOrder);
        image.setCover(cover);
        image.setCreatedByAccountId(UUID.randomUUID());
        return image;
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

    @Test
    void searchPublic_whenElasticsearchReturnsEmpty_shouldFallbackToDatabaseFilters() {
        when(tourPackageSearchService.searchPublishedPackageIds(
                any(), any(), any(), any(), any(), any(), any(), any(Integer.class)))
                .thenReturn(List.of());
        when(tourPackageRepository.findByStatusOrderByNameAsc(TourPackageStatus.PUBLISHED))
                .thenReturn(List.of(
                        makePublished("Bao tang lich su", new BigDecimal("850000")),
                        makePublished("Cong vien nuoc", new BigDecimal("650000"))));

        List<PublicTourPackageResponse> responses = publicTourPackageService.searchPublic(
                null, null, null, null, null, null, "Bao");

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).name()).isEqualTo("Bao tang lich su");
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

    @Test
    void findPublicById_published_shouldReturnGeneratedImageUrls() {
        TourPackage published = makePublished("Gói có ảnh public", new BigDecimal("850000"));
        TourPackageImage cover = makeImage(published, true, 0);
        TourPackageImage gallery = makeImage(published, false, 1);
        when(tourPackageRepository.findByIdAndStatus(published.getId(), TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.of(published));
        when(tourPackageImageRepository.findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(published.getId()))
                .thenReturn(List.of(cover, gallery));
        when(mediaStorageService.generatePresignedGetUrl(any()))
                .thenAnswer(inv -> "https://cdn.example/" + inv.getArgument(0));

        PublicTourPackageResponse response = publicTourPackageService.findPublicById(published.getId());

        assertThat(response.images()).hasSize(2);
        assertThat(response.images().get(0).isCover()).isTrue();
        assertThat(response.images().get(0).url()).startsWith("https://cdn.example/");
    }

    @Test
    void findPublicById_shouldSortItineraryChronologicallyAndPreferItemTitle() {
        TourPackage published = makePublished("Gói Hà Nội", new BigDecimal("350000"));
        Destination museum = new Destination();
        museum.setName("Bảo tàng Lịch sử quân sự Việt Nam");
        Activity activity = new Activity();
        activity.setName("Tham quan khu trưng bày trong nhà");
        activity.setDestination(museum);

        TourPackageItineraryItem dropoff = itineraryStop(published, ActivityKind.DROPOFF, 1, LocalTime.of(17, 0), 1, null, null);
        TourPackageItineraryItem pickup = itineraryStop(published, ActivityKind.PICKUP, 0, LocalTime.of(7, 0), 0, null, null);
        TourPackageItineraryItem morning = itineraryStop(published, ActivityKind.NORMAL, 2, LocalTime.of(9, 30), 1,
                activity, "Vào cổng & tham quan trong nhà");

        when(tourPackageRepository.findByIdAndStatus(published.getId(), TourPackageStatus.PUBLISHED))
                .thenReturn(Optional.of(published));
        when(itineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(published.getId()))
                .thenReturn(List.of(dropoff, pickup, morning));

        PublicTourPackageResponse response = publicTourPackageService.findPublicById(published.getId());

        assertThat(response.itineraryItems()).hasSize(3);
        assertThat(response.itineraryItems().get(0).kind()).isEqualTo("PICKUP");
        assertThat(response.itineraryItems().get(0).timeOfDay()).isEqualTo(LocalTime.of(7, 0));
        assertThat(response.itineraryItems().get(1).title()).isEqualTo("Vào cổng & tham quan trong nhà");
        assertThat(response.itineraryItems().get(1).activityName()).isEqualTo("Tham quan khu trưng bày trong nhà");
        assertThat(response.itineraryItems().get(2).kind()).isEqualTo("DROPOFF");
        assertThat(response.itineraryItems().get(2).timeOfDay()).isEqualTo(LocalTime.of(17, 0));
    }

    private static TourPackageItineraryItem itineraryStop(
            TourPackage tourPackage,
            ActivityKind kind,
            int sortOrder,
            LocalTime timeOfDay,
            int dayNo,
            Activity activity,
            String title) {
        TourPackageItineraryItem item = new TourPackageItineraryItem();
        item.setId(UUID.randomUUID());
        item.setTourPackage(tourPackage);
        item.setKind(kind);
        item.setSortOrder(sortOrder);
        item.setTimeOfDay(timeOfDay);
        item.setDayNo(dayNo);
        item.setActivity(activity);
        item.setTitle(title);
        return item;
    }
}

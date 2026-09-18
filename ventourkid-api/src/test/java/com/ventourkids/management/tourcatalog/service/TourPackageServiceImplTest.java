package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.service.MediaStorageService;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.repository.DestinationRepository;
import com.ventourkids.management.tourcatalog.dto.AddItineraryItemRequest;
import com.ventourkids.management.tourcatalog.dto.CreateTourPackageRequest;
import com.ventourkids.management.tourcatalog.dto.TourPackageItineraryItemResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageImageResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageResponse;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-TOURPACKAGE-TDD-001 (PKG-TC-001..005). Oracle: ADR-09
 * (state machine, no publish preconditions) + KTBMS-TOURPACKAGE-EDS-000 §10.
 */
@ExtendWith(MockitoExtension.class)
class TourPackageServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a3");
    private static final UUID ACTOR_STAFF_PROFILE_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b3");
    private static final UUID PACKAGE_ID = UUID.randomUUID();

    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private TourPackageItineraryItemRepository itineraryItemRepository;
    @Mock
    private ActivityRepository activityRepository;
    @Mock
    private DestinationRepository destinationRepository;
    @Mock
    private TourPackageImageRepository tourPackageImageRepository;
    @Mock
    private MediaStorageService mediaStorageService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TourPackageService tourPackageService;

    @BeforeEach
    void setUp() {
        tourPackageService = new TourPackageServiceImpl(tourPackageRepository, itineraryItemRepository,
                activityRepository, destinationRepository, tourPackageImageRepository,
                mediaStorageService, eventPublisher);
        // toResponse() enriches with tags + itinerary count on every mapping.
        lenient().when(itineraryItemRepository.findByTourPackage_IdOrderByDayNoAscTimeOfDayAsc(any())).thenReturn(List.of());
        lenient().when(itineraryItemRepository.findByTourPackage_IdOrderBySortOrderAscDayNoAscTimeOfDayAsc(any()))
                .thenReturn(List.of());
        lenient().when(tourPackageImageRepository.findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(any()))
                .thenReturn(List.of());
    }

    private TourPackage makePackage(TourPackageStatus status) {
        TourPackage tourPackage = new TourPackage();
        tourPackage.setId(PACKAGE_ID);
        tourPackage.setName("Khám phá Bảo tàng & Làng nghề"); // FX-203..205
        tourPackage.setTargetGrade("Khối 4 - 5");
        tourPackage.setStatus(status);
        tourPackage.setCreatedByStaffProfileId(ACTOR_STAFF_PROFILE_ID);
        return tourPackage;
    }

    private Activity makeActivity(DestinationStatus destinationStatus, ActivityStatus activityStatus) {
        Destination destination = new Destination();
        destination.setId(UUID.randomUUID());
        destination.setName("Bảo tàng Dân tộc học Việt Nam");
        destination.setStatus(destinationStatus);
        Activity activity = new Activity();
        activity.setId(UUID.randomUUID());
        activity.setName("Tham quan có hướng dẫn viên");
        activity.setDestination(destination);
        activity.setStatus(activityStatus);
        return activity;
    }

    private AddItineraryItemRequest makeItineraryRequest(UUID activityId) {
        AddItineraryItemRequest req = new AddItineraryItemRequest();
        req.setDayNo(1);
        req.setTimeOfDay(LocalTime.parse("08:00"));
        req.setActivityId(activityId);
        return req;
    }

    private CreateTourPackageRequest.ItineraryLine itineraryLine(String activityClientKey, LocalTime timeOfDay,
            int sortOrder) {
        CreateTourPackageRequest.ItineraryLine line = new CreateTourPackageRequest.ItineraryLine();
        line.setKind(ActivityKind.NORMAL);
        line.setActivityClientKey(activityClientKey);
        line.setTitle("Bước lịch trình");
        line.setDayNo(1);
        line.setTimeOfDay(timeOfDay);
        line.setSortOrder(sortOrder);
        return line;
    }

    private MockMultipartFile imageFile(String filename, String contentType) {
        return new MockMultipartFile("images", filename, contentType, "image-bytes".getBytes());
    }

    private DocumentMetadata makeDocumentMetadata(UUID id) {
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(id);
        metadata.setBucketName("test-bucket");
        metadata.setObjectKey("tour-packages/" + PACKAGE_ID + "/" + id + ".jpg");
        metadata.setOriginalFilename("catalog.jpg");
        metadata.setMimeType("image/jpeg");
        metadata.setSizeBytes(11L);
        return metadata;
    }

    // PKG-TC-001 — Oracle: ADR-09 §Decision (create → DRAFT)
    @Test
    void create_shouldDefaultStatusDraft() {
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Khám phá Bảo tàng & Làng nghề");
        req.setTargetGrade("Khối 4 - 5");

        TourPackageResponse response = tourPackageService.create(req, ACTOR_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(TourPackageStatus.DRAFT);
    }

    // Itinerary is captured inline at create (mirrors the booking proposal flow) —
    // each line is persisted in the same transaction as the package.
    @Test
    void create_withInlineItinerary_shouldPersistEachLine() {
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> inv.getArgument(0));
        Activity activity = makeActivity(DestinationStatus.ACTIVE, ActivityStatus.ACTIVE);
        when(activityRepository.findById(activity.getId())).thenReturn(Optional.of(activity));
        when(itineraryItemRepository.save(any(TourPackageItineraryItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Gói có lịch trình sẵn");
        req.setTargetGrade("Khối 4 - 5");
        CreateTourPackageRequest.ItineraryLine pickup = new CreateTourPackageRequest.ItineraryLine();
        pickup.setKind(ActivityKind.PICKUP);
        pickup.setDayNo(1);
        pickup.setTimeOfDay(LocalTime.parse("06:30"));
        CreateTourPackageRequest.ItineraryLine normal = new CreateTourPackageRequest.ItineraryLine();
        normal.setKind(ActivityKind.NORMAL);
        normal.setDayNo(1);
        normal.setTimeOfDay(LocalTime.parse("09:00"));
        normal.setActivityId(activity.getId());
        req.setItinerary(List.of(pickup, normal));

        tourPackageService.create(req, ACTOR_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        verify(itineraryItemRepository, times(2)).save(any(TourPackageItineraryItem.class));
    }

    @Test
    void create_withInlineActivityTemplate_shouldCreateActivityThenPersistItineraryLine() {
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> {
            TourPackage tourPackage = inv.getArgument(0);
            tourPackage.setId(PACKAGE_ID);
            return tourPackage;
        });
        Destination destination = new Destination();
        destination.setId(UUID.randomUUID());
        destination.setName("Bảo tàng Dân tộc học Việt Nam");
        destination.setStatus(DestinationStatus.ACTIVE);
        when(destinationRepository.findById(destination.getId())).thenReturn(Optional.of(destination));
        when(activityRepository.save(any(Activity.class))).thenAnswer(inv -> {
            Activity activity = inv.getArgument(0);
            activity.setId(UUID.randomUUID());
            return activity;
        });
        when(activityRepository.findById(any())).thenAnswer(inv -> {
            Activity activity = new Activity();
            activity.setId(inv.getArgument(0));
            activity.setName("Tham quan khu trưng bày");
            activity.setDestination(destination);
            activity.setStatus(ActivityStatus.ACTIVE);
            return Optional.of(activity);
        });
        when(itineraryItemRepository.save(any(TourPackageItineraryItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CreateTourPackageRequest.ActivityTemplateLine activityLine = new CreateTourPackageRequest.ActivityTemplateLine();
        activityLine.setClientKey("act-1");
        activityLine.setName("Tham quan khu trưng bày");
        activityLine.setDetail("Hoạt động dùng lại tại điểm đến");
        activityLine.setDestinationId(destination.getId());

        CreateTourPackageRequest.ItineraryLine itineraryLine = new CreateTourPackageRequest.ItineraryLine();
        itineraryLine.setKind(ActivityKind.NORMAL);
        itineraryLine.setActivityClientKey("act-1");
        itineraryLine.setTitle("Tập trung tại sảnh chính");
        itineraryLine.setDayNo(1);
        itineraryLine.setTimeOfDay(LocalTime.parse("09:00"));

        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Gói tạo activity khi lưu nháp");
        req.setTargetGrade("Khối 4 - 5");
        req.setActivities(List.of(activityLine));
        req.setItinerary(List.of(itineraryLine));

        tourPackageService.create(req, ACTOR_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        verify(activityRepository).save(any(Activity.class));
        verify(itineraryItemRepository).save(any(TourPackageItineraryItem.class));
    }

    @Test
    void createWithImages_shouldUploadMultipleImagesAndMarkSelectedCover() {
        List<TourPackageImage> savedImages = new ArrayList<>();
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> {
            TourPackage tourPackage = inv.getArgument(0);
            tourPackage.setId(PACKAGE_ID);
            return tourPackage;
        });
        when(tourPackageImageRepository.countByTourPackage_Id(PACKAGE_ID)).thenReturn(0L);
        when(tourPackageImageRepository.save(any(TourPackageImage.class))).thenAnswer(inv -> {
            TourPackageImage image = inv.getArgument(0);
            image.setId(UUID.randomUUID());
            savedImages.add(image);
            return image;
        });
        when(tourPackageImageRepository.findByTourPackage_IdOrderBySortOrderAscCreatedAtAsc(PACKAGE_ID))
                .thenAnswer(inv -> savedImages);
        when(mediaStorageService.uploadTourPackageImage(any(byte[].class), any(), any(), eq(PACKAGE_ID)))
                .thenAnswer(inv -> makeDocumentMetadata(UUID.randomUUID()));
        when(mediaStorageService.generatePresignedGetUrl(any()))
                .thenAnswer(inv -> "https://cdn.example/" + inv.getArgument(0));

        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Gói có ảnh catalog");
        req.setTargetGrade("Khối 4 - 5");

        TourPackageResponse response = tourPackageService.createWithImages(req,
                new MockMultipartFile[] {
                        imageFile("cover.jpg", "image/jpeg"),
                        imageFile("gallery.png", "image/png")
                },
                1,
                List.of("Ảnh bìa", "Ảnh hoạt động"),
                ACTOR_STAFF_PROFILE_ID,
                ACTOR_ACCOUNT_ID);

        assertThat(response.images()).hasSize(2);
        assertThat(response.images()).extracting(TourPackageImageResponse::isCover).containsExactly(false, true);
        assertThat(response.images()).extracting(TourPackageImageResponse::caption)
                .containsExactly("Ảnh bìa", "Ảnh hoạt động");
        assertThat(savedImages).extracting(TourPackageImage::getSortOrder).containsExactly(0, 1);
        verify(mediaStorageService).uploadTourPackageImage(any(byte[].class), eq("cover.jpg"), eq("image/jpeg"),
                eq(PACKAGE_ID));
        verify(mediaStorageService).uploadTourPackageImage(any(byte[].class), eq("gallery.png"), eq("image/png"),
                eq(PACKAGE_ID));
    }

    @Test
    void createWithImages_whenUnsupportedFileType_shouldRejectBeforeSaving() {
        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Gói lỗi ảnh");
        req.setTargetGrade("Khối 4 - 5");

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.createWithImages(req,
                        new MockMultipartFile[] { imageFile("notes.txt", "text/plain") },
                        0,
                        List.of(),
                        ACTOR_STAFF_PROFILE_ID,
                        ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_IMAGE_UNSUPPORTED_TYPE");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(tourPackageRepository, never()).save(any());
        verify(mediaStorageService, never()).uploadTourPackageImage(any(), any(), any(), any());
    }

    @Test
    void createWithImages_whenMoreThanTenImages_shouldRejectBeforeSaving() {
        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Gói quá nhiều ảnh");
        req.setTargetGrade("Khối 4 - 5");
        MockMultipartFile[] images = java.util.stream.IntStream.range(0, 11)
                .mapToObj(index -> imageFile("image-" + index + ".webp", "image/webp"))
                .toArray(MockMultipartFile[]::new);

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.createWithImages(req, images, 0, List.of(),
                        ACTOR_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_IMAGE_LIMIT_EXCEEDED");
        verify(tourPackageRepository, never()).save(any());
        verify(mediaStorageService, never()).uploadTourPackageImage(any(), any(), any(), any());
    }

    // The single-anchor invariant also holds within one inline create submission.
    @Test
    void create_withDuplicatePickupInline_shouldThrowAnchorSlotExists() {
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(itineraryItemRepository.save(any(TourPackageItineraryItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Gói lỗi 2 đón");
        req.setTargetGrade("Khối 4 - 5");
        CreateTourPackageRequest.ItineraryLine p1 = new CreateTourPackageRequest.ItineraryLine();
        p1.setKind(ActivityKind.PICKUP);
        p1.setDayNo(1);
        p1.setTimeOfDay(LocalTime.parse("06:30"));
        CreateTourPackageRequest.ItineraryLine p2 = new CreateTourPackageRequest.ItineraryLine();
        p2.setKind(ActivityKind.PICKUP);
        p2.setDayNo(1);
        p2.setTimeOfDay(LocalTime.parse("07:00"));
        req.setItinerary(List.of(p1, p2));

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.create(req, ACTOR_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ANCHOR_SLOT_EXISTS");
    }

    // PKG-TC-002 — anti-overengineering test. Oracle: ADR-09 §Consequences —
    // publish() must succeed with NULL durationDays/basePrice and no itinerary;
    // any implementation adding that validation violates the spec.
    @Test
    void publish_withoutDurationOrPrice_shouldSucceed() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        draft.setDurationDays(null);
        draft.setBasePrice(null);
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        TourPackageResponse response = tourPackageService.publish(PACKAGE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(TourPackageStatus.PUBLISHED);
    }

    // PKG-TC-003 — Oracle: ADR-09 §Consequences (two-level ACTIVE check passes)
    @Test
    void addItineraryItem_whenActivityAndDestinationActive_shouldSucceed() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        Activity activity = makeActivity(DestinationStatus.ACTIVE, ActivityStatus.ACTIVE); // FX-201
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));
        when(activityRepository.findById(activity.getId())).thenReturn(Optional.of(activity));
        when(itineraryItemRepository.save(any(TourPackageItineraryItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        TourPackageItineraryItemResponse response = tourPackageService.addItineraryItem(
                PACKAGE_ID, makeItineraryRequest(activity.getId()), ACTOR_ACCOUNT_ID);

        assertThat(response.activityId()).isEqualTo(activity.getId());
        assertThat(response.destinationName()).isEqualTo("Bảo tàng Dân tộc học Việt Nam");
    }

    // PKG-TC-004 — the most important test of the 3-module chain. Oracle: ADR-08
    // §Consequences gap + ADR-09 (activity ACTIVE but destination INACTIVE must fail)
    @Test
    void addItineraryItem_whenActivityDestinationInactive_shouldThrowNotUsableAndNeverSave() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        Activity activity = makeActivity(DestinationStatus.INACTIVE, ActivityStatus.ACTIVE); // FX-202
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));
        when(activityRepository.findById(activity.getId())).thenReturn(Optional.of(activity));

        AppException exception = assertThrows(AppException.class, () -> tourPackageService.addItineraryItem(
                PACKAGE_ID, makeItineraryRequest(activity.getId()), ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ACTIVITY_NOT_USABLE");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(itineraryItemRepository, never()).save(any());
    }

    // PKG-TC-004 (companion) — inactive ACTIVITY with active destination fails the same way
    @Test
    void addItineraryItem_whenActivityInactive_shouldThrowNotUsable() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        Activity activity = makeActivity(DestinationStatus.ACTIVE, ActivityStatus.INACTIVE);
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));
        when(activityRepository.findById(activity.getId())).thenReturn(Optional.of(activity));

        AppException exception = assertThrows(AppException.class, () -> tourPackageService.addItineraryItem(
                PACKAGE_ID, makeItineraryRequest(activity.getId()), ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ACTIVITY_NOT_USABLE");
        verify(itineraryItemRepository, never()).save(any());
    }

    // Oracle: KTBMS-TOURPACKAGE-EDS-000 §10 (PKG_ACTIVITY_NOT_FOUND — distinct from NOT_USABLE)
    @Test
    void addItineraryItem_whenActivityMissing_shouldThrowNotFound() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        UUID missingActivityId = UUID.randomUUID();
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));
        when(activityRepository.findById(missingActivityId)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class, () -> tourPackageService.addItineraryItem(
                PACKAGE_ID, makeItineraryRequest(missingActivityId), ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ACTIVITY_NOT_FOUND");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // Anchor slot (ADR-BOOKING-student-pickup-dropoff-and-school-anchor, option B) —
    // a PICKUP/DROPOFF slot is generic: no activity lookup, saved with activity == null.
    @Test
    void addItineraryItem_pickupSlot_shouldSaveWithoutActivity() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));
        when(itineraryItemRepository.existsByTourPackage_IdAndKind(PACKAGE_ID, ActivityKind.PICKUP))
                .thenReturn(false);
        when(itineraryItemRepository.save(any(TourPackageItineraryItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AddItineraryItemRequest req = new AddItineraryItemRequest();
        req.setDayNo(1);
        req.setTimeOfDay(LocalTime.parse("06:30"));
        req.setKind(ActivityKind.PICKUP); // no activityId — generic slot

        TourPackageItineraryItemResponse response = tourPackageService.addItineraryItem(
                PACKAGE_ID, req, ACTOR_ACCOUNT_ID);

        assertThat(response.kind()).isEqualTo(ActivityKind.PICKUP);
        assertThat(response.activityId()).isNull();
        assertThat(response.destinationId()).isNull();
        verify(activityRepository, never()).findById(any());
    }

    // A NORMAL stop still requires an activity — omitting it is a client error, not a silent no-op.
    @Test
    void addItineraryItem_normalWithoutActivity_shouldThrowActivityRequired() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));

        AddItineraryItemRequest req = new AddItineraryItemRequest();
        req.setDayNo(1);
        req.setTimeOfDay(LocalTime.parse("09:00")); // kind null → NORMAL, activityId null

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.addItineraryItem(PACKAGE_ID, req, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ACTIVITY_REQUIRED");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(itineraryItemRepository, never()).save(any());
    }

    // A package holds at most one PICKUP and one DROPOFF slot.
    @Test
    void addItineraryItem_duplicatePickup_shouldThrowAnchorSlotExists() {
        TourPackage draft = makePackage(TourPackageStatus.DRAFT);
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(draft));
        when(itineraryItemRepository.existsByTourPackage_IdAndKind(PACKAGE_ID, ActivityKind.PICKUP))
                .thenReturn(true);

        AddItineraryItemRequest req = new AddItineraryItemRequest();
        req.setDayNo(1);
        req.setTimeOfDay(LocalTime.parse("06:30"));
        req.setKind(ActivityKind.PICKUP);

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.addItineraryItem(PACKAGE_ID, req, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ANCHOR_SLOT_EXISTS");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(itineraryItemRepository, never()).save(any());
    }

    @Test
    void create_withInterleavedDestinationsOnSameDay_shouldReject() {
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> {
            TourPackage tourPackage = inv.getArgument(0);
            tourPackage.setId(PACKAGE_ID);
            return tourPackage;
        });

        Destination destinationOne = new Destination();
        destinationOne.setId(UUID.randomUUID());
        destinationOne.setStatus(DestinationStatus.ACTIVE);
        Destination destinationTwo = new Destination();
        destinationTwo.setId(UUID.randomUUID());
        destinationTwo.setStatus(DestinationStatus.ACTIVE);
        when(destinationRepository.findById(destinationOne.getId())).thenReturn(Optional.of(destinationOne));
        when(destinationRepository.findById(destinationTwo.getId())).thenReturn(Optional.of(destinationTwo));
        when(activityRepository.save(any(Activity.class))).thenAnswer(inv -> {
            Activity activity = inv.getArgument(0);
            activity.setId(UUID.randomUUID());
            return activity;
        });

        CreateTourPackageRequest.ActivityTemplateLine activityOne = new CreateTourPackageRequest.ActivityTemplateLine();
        activityOne.setClientKey("act-1");
        activityOne.setName("Hoạt động 1");
        activityOne.setDestinationId(destinationOne.getId());

        CreateTourPackageRequest.ActivityTemplateLine activityTwo = new CreateTourPackageRequest.ActivityTemplateLine();
        activityTwo.setClientKey("act-2");
        activityTwo.setName("Hoạt động 2");
        activityTwo.setDestinationId(destinationTwo.getId());

        CreateTourPackageRequest.ItineraryLine morning = itineraryLine("act-1", LocalTime.parse("08:00"), 0);
        CreateTourPackageRequest.ItineraryLine midday = itineraryLine("act-2", LocalTime.parse("10:00"), 1);
        CreateTourPackageRequest.ItineraryLine afternoon = itineraryLine("act-1", LocalTime.parse("14:00"), 2);

        CreateTourPackageRequest req = new CreateTourPackageRequest();
        req.setName("Gói xen kẽ địa điểm");
        req.setTargetGrade("Khối 4 - 5");
        req.setActivities(List.of(activityOne, activityTwo));
        req.setItinerary(List.of(morning, midday, afternoon));

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.create(req, ACTOR_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ITINERARY_DESTINATION_INTERLEAVED");
        verify(itineraryItemRepository, never()).save(any());
    }

    // PKG-TC-005 — Oracle: ADR-09 §Decision (ARCHIVED terminal — no way out)
    @Test
    void archivedIsTerminal_allTransitionsOutMustThrow() {
        when(tourPackageRepository.findById(PACKAGE_ID))
                .thenAnswer(inv -> Optional.of(makePackage(TourPackageStatus.ARCHIVED))); // FX-205, fresh per call

        for (var action : List.<java.util.function.Supplier<TourPackageResponse>>of(
                () -> tourPackageService.publish(PACKAGE_ID, ACTOR_ACCOUNT_ID),
                () -> tourPackageService.deactivate(PACKAGE_ID, ACTOR_ACCOUNT_ID),
                () -> tourPackageService.reactivate(PACKAGE_ID, ACTOR_ACCOUNT_ID),
                () -> tourPackageService.archive(PACKAGE_ID, ACTOR_ACCOUNT_ID))) {
            AppException exception = assertThrows(AppException.class, action::get);
            assertThat(exception.getCode()).isEqualTo("PKG_INVALID_STATUS_TRANSITION");
            assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        }
        verify(tourPackageRepository, never()).save(any());
    }

    // State machine edges — Oracle: ADR-09 §Decision
    @Test
    void deactivate_fromDraft_shouldThrowInvalidTransition() {
        when(tourPackageRepository.findById(PACKAGE_ID)).thenReturn(Optional.of(makePackage(TourPackageStatus.DRAFT)));

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.deactivate(PACKAGE_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_INVALID_STATUS_TRANSITION");
    }

    @Test
    void reactivate_fromDeactivated_shouldReturnToPublished() {
        when(tourPackageRepository.findById(PACKAGE_ID))
                .thenReturn(Optional.of(makePackage(TourPackageStatus.DEACTIVATED)));
        when(tourPackageRepository.save(any(TourPackage.class))).thenAnswer(inv -> inv.getArgument(0));

        TourPackageResponse response = tourPackageService.reactivate(PACKAGE_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(TourPackageStatus.PUBLISHED);
    }
}

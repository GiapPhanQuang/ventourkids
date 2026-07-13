package com.ventourkids.management.tourcatalog.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.tourcatalog.dto.AddItineraryItemRequest;
import com.ventourkids.management.tourcatalog.dto.CreateTourPackageRequest;
import com.ventourkids.management.tourcatalog.dto.TourPackageItineraryItemResponse;
import com.ventourkids.management.tourcatalog.dto.TourPackageResponse;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageItineraryItem;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.repository.TagRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageItineraryItemRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageTagRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
    private TagRepository tagRepository;
    @Mock
    private TourPackageTagRepository tourPackageTagRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TourPackageService tourPackageService;

    @BeforeEach
    void setUp() {
        tourPackageService = new TourPackageServiceImpl(tourPackageRepository, itineraryItemRepository,
                activityRepository, tagRepository, tourPackageTagRepository, eventPublisher);
        // toResponse() enriches with tags + itinerary count on every mapping.
        lenient().when(tourPackageTagRepository.findByTourPackage_Id(any())).thenReturn(List.of());
        lenient().when(itineraryItemRepository.findByTourPackage_IdOrderByStartTimeAsc(any())).thenReturn(List.of());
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
        req.setStartTime(Instant.parse("2026-09-15T08:00:00Z"));
        req.setActivityId(activityId);
        return req;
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
        pickup.setStartTime(Instant.parse("2026-09-15T06:30:00Z"));
        CreateTourPackageRequest.ItineraryLine normal = new CreateTourPackageRequest.ItineraryLine();
        normal.setKind(ActivityKind.NORMAL);
        normal.setStartTime(Instant.parse("2026-09-15T09:00:00Z"));
        normal.setActivityId(activity.getId());
        req.setItinerary(List.of(pickup, normal));

        tourPackageService.create(req, ACTOR_STAFF_PROFILE_ID, ACTOR_ACCOUNT_ID);

        verify(itineraryItemRepository, times(2)).save(any(TourPackageItineraryItem.class));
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
        p1.setStartTime(Instant.parse("2026-09-15T06:30:00Z"));
        CreateTourPackageRequest.ItineraryLine p2 = new CreateTourPackageRequest.ItineraryLine();
        p2.setKind(ActivityKind.PICKUP);
        p2.setStartTime(Instant.parse("2026-09-15T07:00:00Z"));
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
        req.setStartTime(Instant.parse("2026-09-15T06:30:00Z"));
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
        req.setStartTime(Instant.parse("2026-09-15T09:00:00Z")); // kind null → NORMAL, activityId null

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
        req.setStartTime(Instant.parse("2026-09-15T06:30:00Z"));
        req.setKind(ActivityKind.PICKUP);

        AppException exception = assertThrows(AppException.class,
                () -> tourPackageService.addItineraryItem(PACKAGE_ID, req, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("PKG_ANCHOR_SLOT_EXISTS");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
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

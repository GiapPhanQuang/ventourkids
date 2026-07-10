package com.ventourkids.management.activity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.activity.dto.ActivityResponse;
import com.ventourkids.management.activity.dto.CreateActivityRequest;
import com.ventourkids.management.activity.dto.UpdateActivityRequest;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.event.ActivityStatusChangedEvent;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.repository.DestinationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-ACTIVITY-TDD-001 (ACT-TC-001..006). Oracle sources:
 * ADR-08 §Decision/§Consequences. The Activity `status` field itself is an
 * inferred design decision (soft-delete principle adopted from Destination —
 * NO direct BR, Confidence: Trung bình, see ADR-08 §Rationale).
 */
@ExtendWith(MockitoExtension.class)
class ActivityServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID ACTIVITY_ID = UUID.randomUUID();

    @Mock
    private ActivityRepository activityRepository;
    @Mock
    private DestinationRepository destinationRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ActivityService activityService;

    @BeforeEach
    void setUp() {
        activityService = new ActivityServiceImpl(activityRepository, destinationRepository, eventPublisher);
    }

    private Destination makeDestination(DestinationStatus status) {
        Destination destination = new Destination();
        destination.setId(UUID.randomUUID());
        destination.setName("Bảo tàng Dân tộc học Việt Nam"); // FX-101/FX-102
        destination.setStatus(status);
        return destination;
    }

    private Activity makeActivity(Destination destination, ActivityStatus status) {
        Activity activity = new Activity();
        activity.setId(ACTIVITY_ID);
        activity.setName("Tham quan có hướng dẫn viên"); // FX-103
        activity.setDetail("Học sinh được hướng dẫn viên dẫn tham quan 60 phút.");
        activity.setDestination(destination);
        activity.setStatus(status);
        return activity;
    }

    private CreateActivityRequest makeCreateRequest(UUID destinationId) {
        CreateActivityRequest req = new CreateActivityRequest();
        req.setName("Tham quan có hướng dẫn viên");
        req.setDetail("Học sinh được hướng dẫn viên dẫn tham quan 60 phút.");
        req.setDestinationId(destinationId);
        return req;
    }

    // ACT-TC-001 — Oracle: ADR-08 §Decision
    @Test
    void create_whenDestinationActive_shouldSucceedWithRealFk() {
        Destination active = makeDestination(DestinationStatus.ACTIVE);
        when(destinationRepository.findById(active.getId())).thenReturn(Optional.of(active));
        when(activityRepository.save(any(Activity.class))).thenAnswer(inv -> inv.getArgument(0));

        ActivityResponse response = activityService.create(makeCreateRequest(active.getId()), ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ActivityStatus.ACTIVE);
        assertThat(response.destinationId()).isEqualTo(active.getId());
        assertThat(response.destinationName()).isEqualTo(active.getName());
    }

    // ACT-TC-002 — Oracle: KTBMS-ACTIVITY-EDS-000 §10 (ACT_DESTINATION_NOT_FOUND, 404)
    @Test
    void create_whenDestinationMissing_shouldThrowNotFoundAndNeverSave() {
        UUID missingDestinationId = UUID.randomUUID();
        when(destinationRepository.findById(missingDestinationId)).thenReturn(Optional.empty());

        AppException exception = assertThrows(AppException.class,
                () -> activityService.create(makeCreateRequest(missingDestinationId), ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("ACT_DESTINATION_NOT_FOUND");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(activityRepository, never()).save(any());
    }

    // ACT-TC-003 — Oracle: ADR-08 §Consequences (rule-by-analogy with BR-54, NOT a
    // direct BR citation — the check ADR-06 delegated to referencing modules)
    @Test
    void create_whenDestinationInactive_shouldThrowNotActiveAndNeverSave() {
        Destination inactive = makeDestination(DestinationStatus.INACTIVE); // FX-102
        when(destinationRepository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        AppException exception = assertThrows(AppException.class,
                () -> activityService.create(makeCreateRequest(inactive.getId()), ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("ACT_DESTINATION_NOT_ACTIVE");
        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(activityRepository, never()).save(any());
    }

    // ACT-TC-004 — Oracle: KTBMS-ACTIVITY-EDS-002 §4.2 (edit switching destination)
    @Test
    void update_whenSwitchingToInactiveDestination_shouldThrowNotActive() {
        Destination currentActive = makeDestination(DestinationStatus.ACTIVE);
        Destination otherInactive = makeDestination(DestinationStatus.INACTIVE);
        Activity activity = makeActivity(currentActive, ActivityStatus.ACTIVE);
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));
        when(destinationRepository.findById(otherInactive.getId())).thenReturn(Optional.of(otherInactive));

        UpdateActivityRequest req = new UpdateActivityRequest();
        req.setName("Tham quan có hướng dẫn viên");
        req.setDestinationId(otherInactive.getId());

        AppException exception = assertThrows(AppException.class,
                () -> activityService.update(ACTIVITY_ID, req, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("ACT_DESTINATION_NOT_ACTIVE");
        verify(activityRepository, never()).save(any());
    }

    // ACT-TC-004 (companion) — keeping the SAME destination on update must NOT
    // re-validate: an activity whose destination went INACTIVE stays editable
    // (accepted gap, ADR-08 §Consequences)
    @Test
    void update_keepingSameNowInactiveDestination_shouldStillSucceed() {
        Destination nowInactive = makeDestination(DestinationStatus.INACTIVE);
        Activity activity = makeActivity(nowInactive, ActivityStatus.ACTIVE);
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));
        when(activityRepository.save(any(Activity.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateActivityRequest req = new UpdateActivityRequest();
        req.setName("Tham quan có hướng dẫn viên (đổi tên)");
        req.setDestinationId(nowInactive.getId());

        ActivityResponse response = activityService.update(ACTIVITY_ID, req, ACTOR_ACCOUNT_ID);

        assertThat(response.name()).isEqualTo("Tham quan có hướng dẫn viên (đổi tên)");
        verify(destinationRepository, never()).findById(any());
    }

    // ACT-TC-005 — Oracle: ADR-08 §Decision (2-state machine) + event payload
    @Test
    void deactivate_whenActive_shouldSetInactiveAndPublishEvent() {
        Activity activity = makeActivity(makeDestination(DestinationStatus.ACTIVE), ActivityStatus.ACTIVE);
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));
        when(activityRepository.save(any(Activity.class))).thenAnswer(inv -> inv.getArgument(0));

        ActivityResponse response = activityService.deactivate(ACTIVITY_ID, ACTOR_ACCOUNT_ID);

        assertThat(response.status()).isEqualTo(ActivityStatus.INACTIVE);
        ArgumentCaptor<ActivityStatusChangedEvent> captor = ArgumentCaptor.forClass(ActivityStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().fromStatus()).isEqualTo(ActivityStatus.ACTIVE);
        assertThat(captor.getValue().toStatus()).isEqualTo(ActivityStatus.INACTIVE);
    }

    // ACT-TC-006 — Oracle: KTBMS-ACTIVITY-EDS-000 §10 (ACT_ALREADY_* 409)
    @Test
    void activate_whenAlreadyActive_shouldThrowConflict() {
        Activity activity = makeActivity(makeDestination(DestinationStatus.ACTIVE), ActivityStatus.ACTIVE);
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));

        AppException exception = assertThrows(AppException.class,
                () -> activityService.activate(ACTIVITY_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("ACT_ALREADY_ACTIVE");
        verify(activityRepository, never()).save(any());
    }

    @Test
    void deactivate_whenAlreadyInactive_shouldThrowConflict() {
        Activity activity = makeActivity(makeDestination(DestinationStatus.ACTIVE), ActivityStatus.INACTIVE);
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));

        AppException exception = assertThrows(AppException.class,
                () -> activityService.deactivate(ACTIVITY_ID, ACTOR_ACCOUNT_ID));

        assertThat(exception.getCode()).isEqualTo("ACT_ALREADY_INACTIVE");
        verify(activityRepository, never()).save(any());
    }
}

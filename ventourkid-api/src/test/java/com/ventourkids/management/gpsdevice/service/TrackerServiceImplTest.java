package com.ventourkids.management.gpsdevice.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.gpsdevice.dto.ChangeTrackerStatusRequest;
import com.ventourkids.management.gpsdevice.dto.RegisterTrackerRequest;
import com.ventourkids.management.gpsdevice.dto.TrackerResponse;
import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.event.TrackerEvents;
import com.ventourkids.management.gpsdevice.repository.TrackerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-RESOURCE-TDD-004 (TRK-TC-001..009). Bám implementation thật:
 * DTO là POJO (setter), events là nested record {@code TrackerEvents.*}. Oracle: EDS-004 §6.1
 * (bảng transition là oracle duy nhất), ADR-RESOURCE-04 (default AVAILABLE, reason bắt buộc LOST/RETIRED).
 */
@ExtendWith(MockitoExtension.class)
class TrackerServiceImplTest {

    private static final UUID ACTOR_ACCOUNT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    @Mock
    private TrackerRepository trackerRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private TrackerService service;

    @BeforeEach
    void setUp() {
        service = new TrackerServiceImpl(trackerRepository, eventPublisher);
    }

    private Tracker makeTracker(TrackerStatus status) {
        Tracker t = new Tracker();
        t.setId(UUID.randomUUID());
        t.setDeviceCode("VTK-0042");
        t.setStatus(status);
        return t;
    }

    private RegisterTrackerRequest registerRequest(String deviceCode) {
        RegisterTrackerRequest req = new RegisterTrackerRequest();
        req.setDeviceCode(deviceCode);
        return req;
    }

    private ChangeTrackerStatusRequest changeRequest(TrackerStatus to, String reason) {
        ChangeTrackerStatusRequest req = new ChangeTrackerStatusRequest();
        req.setStatus(to);
        req.setReason(reason);
        return req;
    }

    // TRK-TC-001 — Oracle: ADR-RESOURCE-04 §Decision (default AVAILABLE; QR ≡ device_code)
    @Test
    void register_shouldNormalizeCodeAndDefaultAvailable() {
        when(trackerRepository.existsByDeviceCode("VTK-0042")).thenReturn(false);
        when(trackerRepository.save(any(Tracker.class))).thenAnswer(inv -> inv.getArgument(0));

        TrackerResponse res = service.register(registerRequest("  vtk-0042 "), ACTOR_ACCOUNT_ID);

        assertThat(res.deviceCode()).isEqualTo("VTK-0042");
        assertThat(res.status()).isEqualTo(TrackerStatus.AVAILABLE);
        ArgumentCaptor<TrackerEvents.Registered> captor = ArgumentCaptor.forClass(TrackerEvents.Registered.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().deviceCode()).isEqualTo("VTK-0042");
    }

    // TRK-TC-002 — deviceCode trùng → 409
    @Test
    void register_whenDuplicateCode_shouldThrowConflict() {
        when(trackerRepository.existsByDeviceCode("VTK-0042")).thenReturn(true);

        AppException ex = assertThrows(AppException.class,
                () -> service.register(registerRequest("vtk-0042"), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TRK_DEVICE_CODE_DUPLICATE");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(trackerRepository, never()).save(any());
    }

    // TRK-TC-003 — Oracle: EDS-004 §6.1 (test viết theo bảng, không theo implementation)
    @ParameterizedTest
    @CsvSource({
            "AVAILABLE,   MAINTENANCE, true,  false",
            "MAINTENANCE, AVAILABLE,   true,  false",
            "AVAILABLE,   LOST,        true,  true",
            "MAINTENANCE, LOST,        true,  true",
            "LOST,        AVAILABLE,   true,  false",
            "AVAILABLE,   RETIRED,     true,  true",
            "MAINTENANCE, RETIRED,     true,  true",
            "LOST,        RETIRED,     true,  true",
            "LOST,        MAINTENANCE, false, false",
            "RETIRED,     AVAILABLE,   false, false",
            "RETIRED,     MAINTENANCE, false, false",
            "RETIRED,     LOST,        false, false"
    })
    void changeStatus_followsTransitionTable(TrackerStatus from, TrackerStatus to, boolean ok, boolean needsReason) {
        Tracker t = makeTracker(from);
        when(trackerRepository.findById(t.getId())).thenReturn(Optional.of(t));
        if (ok) {
            when(trackerRepository.save(any(Tracker.class))).thenAnswer(inv -> inv.getArgument(0));
        }
        ChangeTrackerStatusRequest req = changeRequest(to, needsReason ? "lý do hợp lệ" : null);

        if (ok) {
            assertThat(service.changeStatus(t.getId(), req, ACTOR_ACCOUNT_ID).status()).isEqualTo(to);
        } else {
            assertThatThrownBy(() -> service.changeStatus(t.getId(), req, ACTOR_ACCOUNT_ID))
                    .isInstanceOf(AppException.class)
                    .hasFieldOrPropertyWithValue("code", "TRK_INVALID_STATUS_TRANSITION");
            verify(trackerRepository, never()).save(any());
        }
    }

    // TRK-TC-004 — LOST/RETIRED thiếu reason (null hoặc blank) → 400, không save
    @Test
    void changeStatus_lostWithoutReason_shouldThrowBadRequest() {
        Tracker t = makeTracker(TrackerStatus.AVAILABLE);
        when(trackerRepository.findById(t.getId())).thenReturn(Optional.of(t));

        AppException ex = assertThrows(AppException.class,
                () -> service.changeStatus(t.getId(), changeRequest(TrackerStatus.LOST, "   "), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TRK_REASON_REQUIRED");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(trackerRepository, never()).save(any());
    }

    // TRK-TC-005 — no-op AVAILABLE → AVAILABLE → invalid transition 409
    @Test
    void changeStatus_noOp_shouldThrowInvalidTransition() {
        Tracker t = makeTracker(TrackerStatus.AVAILABLE);
        when(trackerRepository.findById(t.getId())).thenReturn(Optional.of(t));

        AppException ex = assertThrows(AppException.class,
                () -> service.changeStatus(t.getId(), changeRequest(TrackerStatus.AVAILABLE, null), ACTOR_ACCOUNT_ID));

        assertThat(ex.getCode()).isEqualTo("TRK_INVALID_STATUS_TRANSITION");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        verify(trackerRepository, never()).save(any());
    }

    // TRK-TC-006 — event StatusChanged{from,to,reason,actor} đúng payload (audit trail)
    @Test
    void changeStatus_shouldPublishStatusChangedEventWithReason() {
        Tracker t = makeTracker(TrackerStatus.AVAILABLE);
        when(trackerRepository.findById(t.getId())).thenReturn(Optional.of(t));
        when(trackerRepository.save(any(Tracker.class))).thenAnswer(inv -> inv.getArgument(0));

        service.changeStatus(t.getId(), changeRequest(TrackerStatus.LOST, "  rơi trên đường  "), ACTOR_ACCOUNT_ID);

        ArgumentCaptor<TrackerEvents.StatusChanged> captor =
                ArgumentCaptor.forClass(TrackerEvents.StatusChanged.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().fromStatus()).isEqualTo("AVAILABLE");
        assertThat(captor.getValue().toStatus()).isEqualTo("LOST");
        assertThat(captor.getValue().reason()).isEqualTo("rơi trên đường");
        assertThat(captor.getValue().actorAccountId()).isEqualTo(ACTOR_ACCOUNT_ID);
    }

    // TRK-TC-007 — findByDeviceCode chuẩn hóa input; không tồn tại → 404
    @Test
    void findByDeviceCode_shouldNormalizeBeforeLookup() {
        when(trackerRepository.findByDeviceCode("VTK-0042"))
                .thenReturn(Optional.of(makeTracker(TrackerStatus.AVAILABLE)));

        TrackerResponse res = service.findByDeviceCode("  vtk-0042 ");

        assertThat(res.deviceCode()).isEqualTo("VTK-0042");
        verify(trackerRepository).findByDeviceCode("VTK-0042");
    }

    @Test
    void findByDeviceCode_whenMissing_shouldThrowNotFound() {
        when(trackerRepository.findByDeviceCode("VTK-9999")).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> service.findByDeviceCode("vtk-9999"));

        assertThat(ex.getCode()).isEqualTo("TRK_DEVICE_NOT_FOUND");
        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // TRK-TC-008 — status+keyword (trim) đẩy xuống search()
    @Test
    void findAll_shouldPassTrimmedKeywordAndStatusToRepository() {
        when(trackerRepository.search(any(), any())).thenReturn(java.util.List.of());

        service.findAll(TrackerStatus.AVAILABLE, "  vtk  ");

        ArgumentCaptor<TrackerStatus> status = ArgumentCaptor.forClass(TrackerStatus.class);
        ArgumentCaptor<String> keyword = ArgumentCaptor.forClass(String.class);
        verify(trackerRepository).search(status.capture(), keyword.capture());
        assertThat(status.getValue()).isEqualTo(TrackerStatus.AVAILABLE);
        assertThat(keyword.getValue()).isEqualTo("%vtk%");
    }

    // TRK-TC-009 — enum gồm IN_USE (assignment lifecycle) + 4 registry admin values
    @Test
    void trackerStatus_shouldIncludeInUseForAssignmentLifecycle() {
        assertThat(TrackerStatus.values()).containsExactlyInAnyOrder(
                TrackerStatus.AVAILABLE, TrackerStatus.IN_USE,
                TrackerStatus.MAINTENANCE, TrackerStatus.LOST, TrackerStatus.RETIRED);
        assertThat(TrackerStatus.values()).hasSize(5);
    }

    @Test
    void markInUseForAssignment_fromAvailable_setsInUse() {
        Tracker t = makeTracker(TrackerStatus.AVAILABLE);
        when(trackerRepository.findById(t.getId())).thenReturn(Optional.of(t));
        when(trackerRepository.save(any(Tracker.class))).thenAnswer(inv -> inv.getArgument(0));

        service.markInUseForAssignment(t.getId());

        assertThat(t.getStatus()).isEqualTo(TrackerStatus.IN_USE);
        verify(eventPublisher).publishEvent(any(TrackerEvents.StatusChanged.class));
    }

    @Test
    void markAvailableAfterRelease_fromInUse_setsAvailable() {
        Tracker t = makeTracker(TrackerStatus.IN_USE);
        when(trackerRepository.findById(t.getId())).thenReturn(Optional.of(t));
        when(trackerRepository.save(any(Tracker.class))).thenAnswer(inv -> inv.getArgument(0));

        service.markAvailableAfterRelease(t.getId());

        assertThat(t.getStatus()).isEqualTo(TrackerStatus.AVAILABLE);
    }

    @Test
    void markAvailableAfterRelease_leavesMaintenanceUntouched() {
        Tracker t = makeTracker(TrackerStatus.MAINTENANCE);
        when(trackerRepository.findById(t.getId())).thenReturn(Optional.of(t));

        service.markAvailableAfterRelease(t.getId());

        assertThat(t.getStatus()).isEqualTo(TrackerStatus.MAINTENANCE);
        verify(trackerRepository, never()).save(any());
    }
}

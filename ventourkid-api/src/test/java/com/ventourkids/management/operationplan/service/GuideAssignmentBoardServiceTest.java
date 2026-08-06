package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.service.AccompanyingQueryService;
import com.ventourkids.management.operationplan.dto.GuideAssignmentBoardResponse;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage.LoadedVehicle;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link GuideAssignmentBoardService} — dựng bảng gán HDV theo xe: ghép coverage
 * (xe có học sinh) với các dòng accompanying TOUR_GUIDE, không tìm thấy plan thì báo lỗi.
 */
@ExtendWith(MockitoExtension.class)
class GuideAssignmentBoardServiceTest {

    @Mock private OperationPlanRepository planRepository;
    @Mock private OperationVehicleRepository vehicleRepository;
    @Mock private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock private AccompanyingQueryService accompanyingQueryService;
    @Mock private GuideAssignmentCoverageService coverageService;
    @Mock private TourGuideAvailabilityService availabilityService;

    private GuideAssignmentBoardService service;

    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new GuideAssignmentBoardService(
                planRepository, vehicleRepository, accompanyingRepository,
                accompanyingQueryService, coverageService, availabilityService);
    }

    @Test
    void getBoardThrowsWhenPlanMissing() {
        when(planRepository.findById(planId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBoard(planId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Operation plan not found");
    }

    @Test
    void getBoardReturnsEmptyWhenNoVehiclesOrGuides() {
        when(planRepository.findById(planId)).thenReturn(Optional.of(mock(OperationPlan.class)));
        when(coverageService.evaluate(any()))
                .thenReturn(new GuideAssignmentCoverage(0, 0, 0, List.of(), List.of(), List.of()));
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of());
        when(accompanyingRepository.findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                planId, AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(availabilityService.availabilityForGuideIds(any(), any(), any())).thenReturn(Map.of());

        GuideAssignmentBoardResponse response = service.getBoard(planId);

        assertThat(response.vehicles()).isEmpty();
        assertThat(response.guidesOnPlan()).isEmpty();
        assertThat(response.summary()).isNotNull();
    }

    @Test
    void getBoardMapsGuideOntoLoadedVehicle() {
        UUID vehicleId = UUID.randomUUID();
        UUID guideProfileId = UUID.randomUUID();
        UUID accompanyingId = UUID.randomUUID();

        when(planRepository.findById(planId)).thenReturn(Optional.of(mock(OperationPlan.class)));
        when(coverageService.evaluate(any())).thenReturn(new GuideAssignmentCoverage(
                1, 1, 0, List.of(),
                List.of(new LoadedVehicle(vehicleId, "Xe 45 chỗ", "Xe 01", "29B-1", 20, guideProfileId, true, null)),
                List.of()));
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of());

        BookingRosterAccompanying guideRow = mock(BookingRosterAccompanying.class);
        when(guideRow.getId()).thenReturn(accompanyingId);
        when(guideRow.getUserProfileId()).thenReturn(guideProfileId);
        when(guideRow.getOperationVehicleId()).thenReturn(vehicleId);
        when(guideRow.getFullNameMasked()).thenReturn("Võ ***");
        when(guideRow.getPhoneMasked()).thenReturn("093***005");
        when(accompanyingRepository.findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                planId, AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of(guideRow));
        // toResponse returns null -> board falls back to the masked name on the row
        when(accompanyingQueryService.toResponse(guideRow)).thenReturn(null);
        when(availabilityService.availabilityForGuideIds(any(), any(), any())).thenReturn(Map.of());

        GuideAssignmentBoardResponse response = service.getBoard(planId);

        assertThat(response.vehicles()).hasSize(1);
        assertThat(response.vehicles().get(0).guide()).isNotNull();
        assertThat(response.vehicles().get(0).guide().profileId()).isEqualTo(guideProfileId);
        assertThat(response.vehicles().get(0).coverageOk()).isTrue();
        assertThat(response.guidesOnPlan()).hasSize(1);
        assertThat(response.guidesOnPlan().get(0).profileId()).isEqualTo(guideProfileId);
        assertThat(response.guidesOnPlan().get(0).fullName()).isEqualTo("Võ ***");
        assertThat(response.guidesOnPlan().get(0).availabilityStatus()).isEqualTo("AVAILABLE");
    }
}

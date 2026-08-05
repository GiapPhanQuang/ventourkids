package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link GuideAssignmentCoverageService} — coverage G11-guide (xe có HS + HDV ACTIVE).
 */
@ExtendWith(MockitoExtension.class)
class GuideAssignmentCoverageServiceTest {

    @Mock
    private OperationVehicleRepository vehicleRepository;
    @Mock
    private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock
    private BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;

    private GuideAssignmentCoverageService service;

    private OperationPlan plan;
    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new GuideAssignmentCoverageService(
                vehicleRepository, vehicleRosterRepository, bookingRosterStudentRepository, tourGuideProfileRepository);
        plan = new OperationPlan();
        plan.setId(planId);
    }

    private OperationVehicle vehicle(UUID guideId) {
        OperationVehicle v = new OperationVehicle();
        v.setId(UUID.randomUUID());
        v.setVehicleType("Xe 45 chỗ");
        v.setTourGuideProfileId(guideId);
        return v;
    }

    private void activeStudents(long n) {
        when(bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE))
                .thenReturn(n);
    }

    @Test
    void noActiveStudents_notPassed() {
        activeStudents(0);

        GuideAssignmentCoverage cov = service.evaluate(plan);

        assertThat(cov.passed()).isFalse();
        assertThat(cov.totalLoadedVehicles()).isZero();
        assertThat(cov.problems()).isNotEmpty();
    }

    @Test
    void vehiclesPresentButNoneLoaded_notPassed() {
        activeStudents(5);
        OperationVehicle v = vehicle(UUID.randomUUID());
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of(v));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId())).thenReturn(0L);

        GuideAssignmentCoverage cov = service.evaluate(plan);

        assertThat(cov.totalLoadedVehicles()).isZero();
        assertThat(cov.passed()).isFalse();
    }

    @Test
    void loadedVehicleWithActiveGuide_passes() {
        activeStudents(5);
        UUID guideId = UUID.randomUUID();
        OperationVehicle v = vehicle(guideId);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of(v));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId())).thenReturn(3L);
        TourGuideProfile guide = mock(TourGuideProfile.class);
        when(guide.getStatus()).thenReturn(TourGuideStatus.ACTIVE);
        when(tourGuideProfileRepository.findById(guideId)).thenReturn(Optional.of(guide));

        GuideAssignmentCoverage cov = service.evaluate(plan);

        assertThat(cov.totalLoadedVehicles()).isEqualTo(1);
        assertThat(cov.assignedCount()).isEqualTo(1);
        assertThat(cov.missingCount()).isZero();
        assertThat(cov.passed()).isTrue();
        assertThat(cov.loadedVehicles().get(0).coverageOk()).isTrue();
    }

    @Test
    void loadedVehicleWithoutGuide_missing() {
        activeStudents(5);
        OperationVehicle v = vehicle(null);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of(v));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId())).thenReturn(3L);

        GuideAssignmentCoverage cov = service.evaluate(plan);

        assertThat(cov.missingCount()).isEqualTo(1);
        assertThat(cov.assignedCount()).isZero();
        assertThat(cov.missingVehicleIds()).containsExactly(v.getId());
        assertThat(cov.passed()).isFalse();
    }

    @Test
    void loadedVehicleWithInactiveGuide_missing() {
        activeStudents(5);
        UUID guideId = UUID.randomUUID();
        OperationVehicle v = vehicle(guideId);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of(v));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId())).thenReturn(3L);
        TourGuideProfile guide = mock(TourGuideProfile.class);
        when(guide.getStatus()).thenReturn(TourGuideStatus.INACTIVE);
        when(tourGuideProfileRepository.findById(guideId)).thenReturn(Optional.of(guide));

        GuideAssignmentCoverage cov = service.evaluate(plan);

        assertThat(cov.missingCount()).isEqualTo(1);
        assertThat(cov.passed()).isFalse();
    }
}

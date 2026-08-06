package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentVehicleLocationProxyServiceTest {

    @Mock
    private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private VehicleJourneyRepository vehicleJourneyRepository;
    @Mock
    private TrackingAlertRepository trackingAlertRepository;

    private StudentVehicleLocationProxyService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID studentAssignmentId = UUID.randomUUID();
    private final UUID vehicleAssignmentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new StudentVehicleLocationProxyService(
                vehicleRosterRepository,
                trackerAssignmentRepository,
                vehicleJourneyRepository,
                trackingAlertRepository,
                new GeoMath(),
                new ObjectMapper());
    }

    @Test
    void proxiesStudentLocationWhenWithin100mOfVehicle() {
        TrackerAssignment student = studentAssignment(
                "{\"latitude\":10.7626,\"longitude\":106.6601,\"signalStatus\":\"ONLINE\"}");
        TrackerAssignment vehicle = vehicleAssignment(
                "{\"latitude\":10.7627,\"longitude\":106.6602,\"signalStatus\":\"ONLINE\"}");
        stubPlan(student, vehicle, List.of(), List.of());

        StudentVehicleLocationProxyService.ProxyDecision decision = service.resolve(student);

        assertTrue(decision.proxy());
        assertEquals(vehicleId, decision.coLocatedVehicleId());
        assertEquals(0, decision.vehicleCoordinates().latitude().compareTo(new java.math.BigDecimal("10.7627")));
        assertEquals("ONLINE", decision.vehicleSignalStatus());
    }

    @Test
    void keepsDeviceLocationWhenFarFromVehicleWithoutJourney() {
        TrackerAssignment student = studentAssignment(
                "{\"latitude\":10.7626,\"longitude\":106.6601}");
        TrackerAssignment vehicle = vehicleAssignment(
                "{\"latitude\":10.9000,\"longitude\":106.8000}");
        stubPlan(student, vehicle, List.of(), List.of());

        StudentVehicleLocationProxyService.ProxyDecision decision = service.resolve(student);

        assertFalse(decision.proxy());
        assertNull(decision.coLocatedVehicleId());
    }

    @Test
    void proxiesWhenJourneyInTransitAndNoSeparationAlert() {
        TrackerAssignment student = studentAssignment(
                "{\"latitude\":10.9000,\"longitude\":106.8000}");
        TrackerAssignment vehicle = vehicleAssignment(
                "{\"latitude\":10.7626,\"longitude\":106.6601,\"signalStatus\":\"STALE\"}");
        VehicleJourney journey = VehicleJourney.builder()
                .operationVehicleId(vehicleId)
                .status("IN_TRANSIT")
                .build();
        stubPlan(student, vehicle, List.of(journey), List.of());

        StudentVehicleLocationProxyService.ProxyDecision decision = service.resolve(student);

        assertTrue(decision.proxy());
        assertEquals("STALE", decision.vehicleSignalStatus());
    }

    @Test
    void doesNotProxyWhenJourneyInTransitButSeparationAlertOpen() {
        TrackerAssignment student = studentAssignment(
                "{\"latitude\":10.9000,\"longitude\":106.8000}");
        TrackerAssignment vehicle = vehicleAssignment(
                "{\"latitude\":10.7626,\"longitude\":106.6601}");
        VehicleJourney journey = VehicleJourney.builder()
                .operationVehicleId(vehicleId)
                .status("IN_TRANSIT")
                .build();
        TrackingAlert separation = TrackingAlert.builder()
                .assignmentId(studentAssignmentId)
                .alertType("STUDENT_SEPARATION")
                .status("OPEN")
                .build();
        stubPlan(student, vehicle, List.of(journey), List.of(separation));

        StudentVehicleLocationProxyService.ProxyDecision decision = service.resolve(student);

        assertFalse(decision.proxy());
    }

    @Test
    void teacherScopePredicateResolvesForTeacherRole() throws Exception {
        var method = TrackingOperationQueryService.class.getDeclaredMethod("resolveScope", Set.class);
        method.setAccessible(true);
        TrackingOperationQueryService queryService =
                new TrackingOperationQueryService(null);
        Object scope = method.invoke(queryService, Set.of("TEACHER"));
        assertEquals("TEACHER", scope.toString());
    }

    private TrackerAssignment studentAssignment(String lastLocation) {
        return TrackerAssignment.builder()
                .id(studentAssignmentId)
                .operationPlanId(planId)
                .rosterStudentId(studentId)
                .targetType("SELECTED_STUDENT")
                .deviceId(UUID.randomUUID())
                .active(true)
                .lastLocation(lastLocation)
                .build();
    }

    private TrackerAssignment vehicleAssignment(String lastLocation) {
        return TrackerAssignment.builder()
                .id(vehicleAssignmentId)
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .targetType("VEHICLE")
                .deviceId(UUID.randomUUID())
                .active(true)
                .lastLocation(lastLocation)
                .build();
    }

    private void stubPlan(
            TrackerAssignment student,
            TrackerAssignment vehicle,
            List<VehicleJourney> journeys,
            List<TrackingAlert> alerts) {
        OperationVehicleRoster roster = new OperationVehicleRoster(planId, vehicleId, studentId, null);
        when(vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(roster));
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(student, vehicle));
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId))
                .thenReturn(journeys);
        when(trackingAlertRepository.findByOperationPlanIdAndStatus(planId, "OPEN"))
                .thenReturn(alerts);
    }
}

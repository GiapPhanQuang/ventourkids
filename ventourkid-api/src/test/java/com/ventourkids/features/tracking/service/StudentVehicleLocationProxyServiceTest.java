package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.attendance.repository.AttendanceBoardingStateRepository;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith(MockitoExtension.class)
class StudentVehicleLocationProxyServiceTest {

    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private AttendanceBoardingStateRepository attendanceBoardingStateRepository;

    private StudentVehicleLocationProxyService service;

    private final UUID studentId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new StudentVehicleLocationProxyService(
                trackerAssignmentRepository, attendanceBoardingStateRepository, new ObjectMapper());
    }

    @Test
    void keepsPersonalGpsAfterPresentBoardingEvenWhenPersonalGpsIsFarAway() {
        TrackerAssignment student = studentAssignment("{\"latitude\":10.9000,\"longitude\":106.8000}");
        TrackerAssignment vehicle = vehicleAssignment("{\"latitude\":10.7627,\"longitude\":106.6602,\"signalStatus\":\"ONLINE\"}");

        StudentVehicleLocationProxyService.ProxyDecision decision = service.resolveWithContext(
                student, context(vehicle, Map.of(studentId, vehicleId)));

        assertFalse(decision.proxy());
    }

    @Test
    void returnsToPersonalGpsAfterAlightingAttendanceRemovesBoardedState() {
        TrackerAssignment student = studentAssignment("{\"latitude\":10.9000,\"longitude\":106.8000}");
        TrackerAssignment vehicle = vehicleAssignment("{\"latitude\":10.7627,\"longitude\":106.6602}");

        StudentVehicleLocationProxyService.ProxyDecision decision = service.resolveWithContext(
                student, context(vehicle, Map.of()));

        assertFalse(decision.proxy());
    }

    @Test
    void doesNotProxyBoardedStudentWithoutVehicleCoordinates() {
        TrackerAssignment student = studentAssignment("{\"latitude\":10.9000,\"longitude\":106.8000}");
        TrackerAssignment vehicle = vehicleAssignment(null);

        StudentVehicleLocationProxyService.ProxyDecision decision = service.resolveWithContext(
                student, context(vehicle, Map.of(studentId, vehicleId)));

        assertFalse(decision.proxy());
    }

    private StudentVehicleLocationProxyService.PlanContext context(
            TrackerAssignment vehicle, Map<UUID, UUID> boardedStudentVehicleIds) {
        return new StudentVehicleLocationProxyService.PlanContext(
                Map.of(vehicleId, vehicle), boardedStudentVehicleIds);
    }

    private TrackerAssignment studentAssignment(String lastLocation) {
        return TrackerAssignment.builder()
                .operationPlanId(UUID.randomUUID())
                .rosterStudentId(studentId)
                .targetType("SELECTED_STUDENT")
                .deviceId(UUID.randomUUID())
                .active(true)
                .lastLocation(lastLocation)
                .build();
    }

    private TrackerAssignment vehicleAssignment(String lastLocation) {
        return TrackerAssignment.builder()
                .operationVehicleId(vehicleId)
                .targetType("VEHICLE")
                .deviceId(UUID.randomUUID())
                .active(true)
                .lastLocation(lastLocation)
                .build();
    }
}

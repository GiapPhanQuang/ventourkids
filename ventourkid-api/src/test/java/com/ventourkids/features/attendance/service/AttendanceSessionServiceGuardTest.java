package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.parent.service.TripFieldGrantService;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.features.tracking.service.TrackerReplacementService;
import com.ventourkids.features.tracking.service.TrackingIncidentService;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import com.ventourkids.management.operationplan.service.OperationPlanStateMachine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit test cho {@link AttendanceSessionService} — các màn vận hành của HDV/GV phải thuộc tour đang
 * được quản lý (đúng ngày + được phân công); nếu không, chặn với ATT-006 trước khi đọc dữ liệu.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceSessionServiceGuardTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private KafkaEventPublisher kafkaEventPublisher;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private OperationPlanStateMachine operationPlanStateMachine;
    @Mock private TripFieldGrantService tripFieldGrantService;
    @Mock private OperationPlanExecutionService operationPlanExecutionService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private CheckpointProgressService checkpointProgressService;
    @Mock private TrackingIncidentService trackingIncidentService;
    @Mock private TrackerReplacementService trackerReplacementService;
    @Mock private RosterStudentNameResolver rosterStudentNameResolver;

    private AttendanceSessionService service;

    private final UUID actorId = UUID.randomUUID();
    private final UUID tourId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AttendanceSessionService(
                jdbcTemplate, new ObjectMapper(), kafkaEventPublisher, operationPlanRepository,
                operationPlanStateMachine, tripFieldGrantService, operationPlanExecutionService,
                eventPublisher, checkpointProgressService, trackingIncidentService, trackerReplacementService,
                rosterStudentNameResolver, 7);
    }

    // ensureManagedActiveTour uses a single EXISTS query; unstubbed queryForObject returns null,
    // which the guard treats as "not an active managed tour" -> ATT-006.

    @Test
    void getActiveTourItineraryRejectsUnmanagedTour() {
        assertThatThrownBy(() -> service.getActiveTourItinerary(actorId, tourId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Active tour not found");
    }

    @Test
    void listActiveTourSessionsRejectsUnmanagedTour() {
        assertThatThrownBy(() -> service.listActiveTourSessions(actorId, tourId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Active tour not found");
    }
}

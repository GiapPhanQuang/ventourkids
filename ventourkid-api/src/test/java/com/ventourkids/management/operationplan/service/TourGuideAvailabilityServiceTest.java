package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.dto.TourGuideAvailabilityResponse;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourguide.dto.TourGuideResponse;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import com.ventourkids.management.tourguide.service.TourGuideService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TourGuideAvailabilityServiceTest {

    @Mock private OperationPlanRepository planRepository;
    @Mock private OperationCheckpointRepository checkpointRepository;
    @Mock private TourGuideService tourGuideService;
    @Mock private JdbcTemplate jdbcTemplate;

    private TourGuideAvailabilityService service;

    @BeforeEach
    void setUp() {
        service = new TourGuideAvailabilityService(
                planRepository, checkpointRepository, tourGuideService, jdbcTemplate);
    }

    @Test
    void searchForPlan_marksInProgressAndOverlap() throws Exception {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        UUID otherPlanId = UUID.randomUUID();

        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(window(
                        Instant.parse("2026-08-10T08:00:00Z"),
                        Instant.parse("2026-08-10T16:00:00Z")));

        TourGuideResponse guide = new TourGuideResponse(
                guideId, "HDV01", TourGuideStatus.ACTIVE, null, null,
                UUID.randomUUID(), "Nguyen Van A", "a@test.vn", "0901000001",
                Instant.now(), Instant.now());
        when(tourGuideService.findAll(TourGuideStatus.ACTIVE, "Nguyen")).thenReturn(List.of(guide));

        when(jdbcTemplate.query(anyString(), ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class)))
                .thenAnswer(invocation -> {
                    RowMapper<?> mapper = invocation.getArgument(1);
                    ResultSet rs = org.mockito.Mockito.mock(ResultSet.class);
                    when(rs.getObject("guide_id", UUID.class)).thenReturn(guideId);
                    when(rs.getObject("plan_id", UUID.class)).thenReturn(otherPlanId);
                    when(rs.getString("status")).thenReturn("IN_PROGRESS");
                    when(rs.getDate("planned_date")).thenReturn(Date.valueOf("2026-08-10"));
                    when(rs.getTimestamp("window_start"))
                            .thenReturn(Timestamp.from(Instant.parse("2026-08-10T09:00:00Z")));
                    when(rs.getTimestamp("window_end"))
                            .thenReturn(Timestamp.from(Instant.parse("2026-08-10T12:00:00Z")));
                    when(rs.getString("source")).thenReturn("VEHICLE_PRIMARY");
                    return List.of(mapper.mapRow(rs, 0));
                });

        List<TourGuideAvailabilityResponse> result = service.searchForPlan(planId, "Nguyen");

        assertThat(result).hasSize(1);
        TourGuideAvailabilityResponse row = result.get(0);
        assertThat(row.availabilityStatus()).isEqualTo("IN_PROGRESS");
        assertThat(row.available()).isFalse();
        assertThat(row.inProgressElsewhere()).isTrue();
        assertThat(row.timeOverlap()).isTrue();
        assertThat(row.conflicts()).hasSize(1);
        assertThat(row.summary()).contains("Đang thực thi");
    }

    @Test
    void searchForPlan_availableWhenNoConflicts() {
        UUID planId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId)).thenReturn(List.of());

        TourGuideResponse guide = new TourGuideResponse(
                guideId, "HDV02", TourGuideStatus.ACTIVE, null, null,
                UUID.randomUUID(), "Tran Thi B", "b@test.vn", "0901000002",
                Instant.now(), Instant.now());
        when(tourGuideService.findAll(TourGuideStatus.ACTIVE, "Tran")).thenReturn(List.of(guide));
        when(jdbcTemplate.query(anyString(), ArgumentMatchers.<RowMapper<Object>>any(), any(Object[].class)))
                .thenReturn(List.of());

        List<TourGuideAvailabilityResponse> result = service.searchForPlan(planId, "Tran");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).availabilityStatus()).isEqualTo("AVAILABLE");
        assertThat(result.get(0).available()).isTrue();
        assertThat(result.get(0).summary()).isEqualTo("Rảnh");
    }

    private List<OperationCheckpoint> window(Instant pickupAt, Instant dropoffAt) {
        OperationCheckpoint pickup = new OperationCheckpoint();
        pickup.setKind("PICKUP");
        pickup.setSortOrder(0);
        pickup.setPlannedStart(pickupAt);
        OperationCheckpoint dropoff = new OperationCheckpoint();
        dropoff.setKind("DROPOFF");
        dropoff.setSortOrder(1);
        dropoff.setPlannedStart(dropoffAt);
        return List.of(pickup, dropoff);
    }
}

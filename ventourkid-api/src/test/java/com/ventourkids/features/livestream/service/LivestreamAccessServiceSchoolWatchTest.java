package com.ventourkids.features.livestream.service;

import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.livestream.entity.LivestreamSession;
import com.ventourkids.features.livestream.entity.LivestreamStatus;
import com.ventourkids.features.livestream.repository.LivestreamSessionAudienceRepository;
import com.ventourkids.features.parent.service.TripFieldGrantService;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LivestreamAccessServiceSchoolWatchTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private OperationVehicleRepository operationVehicleRepository;
    @Mock private OperationCheckpointRepository operationCheckpointRepository;
    @Mock private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock private LivestreamSessionAudienceRepository audienceRepository;
    @Mock private TripFieldGrantService tripFieldGrantService;
    @Mock private SchoolTourAccessService schoolTourAccessService;

    private LivestreamAccessService service;

    @BeforeEach
    void setUp() {
        service = new LivestreamAccessService(
                jdbcTemplate,
                operationPlanRepository,
                operationVehicleRepository,
                operationCheckpointRepository,
                tourGuideProfileRepository,
                audienceRepository,
                tripFieldGrantService,
                schoolTourAccessService);
    }

    @Test
    void schoolRepCanWatchSessionForOwnSchoolTour() {
        UUID accountId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        LivestreamSession session = new LivestreamSession();
        session.setTourId(tourId);
        session.setOperationVehicleId(vehicleId);
        session.setStatus(LivestreamStatus.LIVE);

        when(tourGuideProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.empty());
        when(schoolTourAccessService.canAccessTourAsSchoolRep(accountId, tourId)).thenReturn(true);

        assertThat(service.canWatchSession(accountId, session)).isTrue();
    }

    @Test
    void schoolRepCannotWatchSessionForOtherSchoolTour() {
        UUID accountId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        LivestreamSession session = new LivestreamSession();
        session.setTourId(tourId);
        session.setOperationVehicleId(vehicleId);
        session.setStatus(LivestreamStatus.LIVE);

        when(tourGuideProfileRepository.findByAccount_Id(accountId)).thenReturn(Optional.empty());
        when(schoolTourAccessService.canAccessTourAsSchoolRep(accountId, tourId)).thenReturn(false);
        when(tripFieldGrantService.hasActive(
                accountId, tourId, TripFieldGrantService.CAP_LIVESTREAM_VIEW, vehicleId))
                .thenReturn(false);

        assertThat(service.canWatchSession(accountId, session)).isFalse();
    }
}

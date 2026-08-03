package com.ventourkids.features.notification.service;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GuideNotificationRecipientResolverTest {

    private static final UUID PLAN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID GUIDE_PROFILE = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ACCOUNT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID ROSTER_ACCOUNT = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Mock
    private OperationVehicleRepository operationVehicleRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private JdbcTemplate jdbcTemplate;

    @InjectMocks
    private GuideNotificationRecipientResolver resolver;

    @Test
    void findAssignedGuideAccountIds_returnsUniqueAccounts() {
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setTourGuideProfileId(GUIDE_PROFILE);
        OperationVehicle empty = new OperationVehicle();
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(PLAN_ID))
                .thenReturn(List.of(vehicle, empty, vehicle));

        TourGuideProfile profile = new TourGuideProfile();
        profile.setId(GUIDE_PROFILE);
        Account account = new Account();
        account.setId(ACCOUNT_ID);
        profile.setAccount(account);
        when(tourGuideProfileRepository.findAllById(Set.of(GUIDE_PROFILE)))
                .thenReturn(List.of(profile));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(PLAN_ID)))
                .thenReturn(List.of());

        assertThat(resolver.findAssignedGuideAccountIds(PLAN_ID)).containsExactly(ACCOUNT_ID);
    }

    @Test
    void findAssignedGuideAccountIds_includesRosterAccompanyingGuides() {
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(PLAN_ID))
                .thenReturn(List.of(new OperationVehicle()));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(PLAN_ID)))
                .thenReturn(List.of(ROSTER_ACCOUNT));

        assertThat(resolver.findAssignedGuideAccountIds(PLAN_ID)).containsExactly(ROSTER_ACCOUNT);
    }

    @Test
    void findAssignedGuideAccountIds_emptyWhenNoGuides() {
        when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(PLAN_ID))
                .thenReturn(List.of(new OperationVehicle()));
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(PLAN_ID)))
                .thenReturn(List.of());

        assertThat(resolver.findAssignedGuideAccountIds(PLAN_ID)).isEmpty();
    }
}

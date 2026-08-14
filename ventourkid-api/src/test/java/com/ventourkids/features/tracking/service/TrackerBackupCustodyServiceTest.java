package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackerBackupCustodyServiceTest {

    @Mock private TrackerAssignmentRepository assignments;
    @Mock private GpsDeviceRepository devices;
    @Mock private OperationPlanRepository plans;
    @Mock private OperationVehicleRepository vehicles;
    @Mock private TourGuideProfileRepository tourGuideProfiles;

    @Test
    void listForGuideReturnsForbiddenWhenAccountHasNoGuideProfile() {
        UUID accountId = UUID.randomUUID();
        when(tourGuideProfiles.findByAccount_Id(accountId)).thenReturn(Optional.empty());
        TrackerBackupCustodyService service = new TrackerBackupCustodyService(
                assignments, devices, plans, vehicles, tourGuideProfiles);

        assertThatThrownBy(() -> service.listForGuide(UUID.randomUUID(), accountId))
                .isInstanceOf(AppException.class)
                .satisfies(error -> {
                    AppException exception = (AppException) error;
                    org.assertj.core.api.Assertions.assertThat(exception.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    org.assertj.core.api.Assertions.assertThat(exception.getCode())
                            .isEqualTo("TRACKER_BACKUP_GUIDE_PROFILE_REQUIRED");
                });
    }
}

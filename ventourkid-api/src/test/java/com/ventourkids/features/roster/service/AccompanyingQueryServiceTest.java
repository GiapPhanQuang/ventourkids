package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link AccompanyingQueryService} — liệt kê người đi kèm theo booking (lọc trạng thái/từ khoá).
 */
@ExtendWith(MockitoExtension.class)
class AccompanyingQueryServiceTest {

    @Mock private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock private OperationPlanRepository operationPlanRepository;

    private AccompanyingQueryService service;

    private final UUID bookingId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AccompanyingQueryService(accompanyingRepository, operationPlanRepository);
    }

    private BookingRosterAccompanying adult(AccompanyingParticipantRole role, int row) {
        BookingRosterAccompanying a = mock(BookingRosterAccompanying.class);
        when(a.getParticipantRole()).thenReturn(role);
        lenient().when(a.getRowNumber()).thenReturn(row);
        return a;
    }

    private void planExists() {
        OperationPlan plan = mock(OperationPlan.class);
        when(plan.getId()).thenReturn(planId);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
    }

    @Test
    void list_noOperationPlan_returnsEmpty() {
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());

        assertThat(service.list(bookingId, null, null)).isEmpty();
    }

    @Test
    void list_noStatusFilter_usesPlanScopedQueryAndMaps() {
        planExists();
        BookingRosterAccompanying a = adult(AccompanyingParticipantRole.TEACHER, 1);
        when(accompanyingRepository.findByOperationPlan_Id(planId)).thenReturn(List.of(a));

        assertThat(service.list(bookingId, null, null)).hasSize(1);
    }

    @Test
    void list_withStatus_usesStatusScopedQuery() {
        planExists();
        BookingRosterAccompanying a = adult(AccompanyingParticipantRole.HOMEROOM_TEACHER, 2);
        when(accompanyingRepository.findByOperationPlan_IdAndRosterStatus(planId, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of(a));

        assertThat(service.list(bookingId, AccompanyingRosterStatus.ACTIVE, null)).hasSize(1);
        verify(accompanyingRepository).findByOperationPlan_IdAndRosterStatus(planId, AccompanyingRosterStatus.ACTIVE);
    }
}

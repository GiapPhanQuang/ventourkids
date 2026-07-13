package com.ventourkids.management.operationplan.service;

import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationPlanServiceImplTest {

    @Mock
    private OperationPlanRepository operationPlanRepository;

    private OperationPlanService operationPlanService;

    @BeforeEach
    void setUp() {
        operationPlanService = new OperationPlanServiceImpl(operationPlanRepository);
    }

    @Test
    void ensureForConfirmedBooking_existingPlan_returnsExistingAndDoesNotSave() {
        UUID bookingId = UUID.randomUUID();
        UUID bookingVersionId = UUID.randomUUID();
        OperationPlan existing = new OperationPlan();
        existing.setId(UUID.randomUUID());
        existing.setBookingId(bookingId);
        existing.setBookingVersionId(bookingVersionId);
        existing.setStatus(OperationPlanStatus.PENDING_PLANNING);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(existing));

        OperationPlan result = operationPlanService.ensureForConfirmedBooking(bookingId, bookingVersionId);

        assertThat(result).isSameAs(existing);
        verify(operationPlanRepository, never()).save(any());
    }

    @Test
    void ensureForConfirmedBooking_missingPlan_createsPendingPlanningPlan() {
        UUID bookingId = UUID.randomUUID();
        UUID bookingVersionId = UUID.randomUUID();
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());
        when(operationPlanRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        OperationPlan result = operationPlanService.ensureForConfirmedBooking(bookingId, bookingVersionId);

        ArgumentCaptor<OperationPlan> captor = ArgumentCaptor.forClass(OperationPlan.class);
        verify(operationPlanRepository).save(captor.capture());
        OperationPlan saved = captor.getValue();
        assertThat(saved.getBookingId()).isEqualTo(bookingId);
        assertThat(saved.getBookingVersionId()).isEqualTo(bookingVersionId);
        assertThat(saved.getStatus()).isEqualTo(OperationPlanStatus.PENDING_PLANNING);
        assertThat(result).isSameAs(saved);
    }
}

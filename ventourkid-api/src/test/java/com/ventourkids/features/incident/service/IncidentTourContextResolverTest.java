package com.ventourkids.features.incident.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentTourContextResolverTest {

    private static final UUID BOOKING_ID = UUID.fromString("90000000-2000-4000-8000-000000000204");
    private static final UUID OPERATION_PLAN_ID = UUID.fromString("90000000-2000-4000-8000-000000000205");

    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private BookingRepository bookingRepository;

    private IncidentTourContextResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new IncidentTourContextResolver(operationPlanRepository, bookingRepository);
    }

    @Test
    void resolve_mapsOperationPlanIdToBookingAndInstance() {
        OperationPlan plan = new OperationPlan();
        plan.setId(OPERATION_PLAN_ID);
        plan.setBookingId(BOOKING_ID);
        when(operationPlanRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(plan));

        IncidentTourContextResolver.TourContext context =
                resolver.resolve(OPERATION_PLAN_ID, null);

        assertThat(context.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(context.operationPlanId()).isEqualTo(OPERATION_PLAN_ID);
        assertThat(context.incomingWasOperationPlan()).isTrue();
    }

    @Test
    void resolve_mapsBookingIdToBookingAndLinkedOperationPlan() {
        when(operationPlanRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());
        when(bookingRepository.existsById(BOOKING_ID)).thenReturn(true);

        OperationPlan plan = new OperationPlan();
        plan.setId(OPERATION_PLAN_ID);
        plan.setBookingId(BOOKING_ID);
        when(operationPlanRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(plan));

        IncidentTourContextResolver.TourContext context = resolver.resolve(BOOKING_ID, null);

        assertThat(context.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(context.operationPlanId()).isEqualTo(OPERATION_PLAN_ID);
        assertThat(context.incomingWasOperationPlan()).isFalse();
    }

    @Test
    void resolve_unknownTourRefThrows() {
        UUID unknown = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        when(operationPlanRepository.findById(unknown)).thenReturn(Optional.empty());
        when(bookingRepository.existsById(unknown)).thenReturn(false);

        assertThatThrownBy(() -> resolver.resolve(unknown, null))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Tour not found");
    }
}

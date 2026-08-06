package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.roster.config.RosterRetentionProperties;
import com.ventourkids.features.roster.dto.UpsertRosterStudentRequest;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link RosterStudentCommandService} — cổng chỉnh sửa roster: chỉ khi booking CONFIRMED,
 * plan chưa khoá, học sinh còn ACTIVE; DOB sai định dạng bị chặn.
 */
@ExtendWith(MockitoExtension.class)
class RosterStudentCommandServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private BookingRosterStudentRepository studentRepository;
    @Mock private RosterImportBatchRepository batchRepository;
    @Mock private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock private StudentIdentityService identityService;
    @Mock private RosterRowValidator rowValidator;
    @Mock private RosterRetentionProperties retentionProperties;
    @Mock private RosterStudentQueryService queryService;

    private RosterStudentCommandService service;

    private final UUID bookingId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RosterStudentCommandService(
                bookingRepository, operationPlanRepository, studentRepository, batchRepository,
                vehicleRosterRepository, identityService, rowValidator, retentionProperties, queryService);
    }

    private Booking confirmedBooking() {
        Booking booking = mock(Booking.class);
        when(booking.getStatus()).thenReturn(BookingStatus.CONFIRMED);
        lenient().when(booking.getSchoolId()).thenReturn(schoolId);
        return booking;
    }

    private OperationPlan unlockedPlan() {
        OperationPlan plan = mock(OperationPlan.class);
        when(plan.getRosterLockedAt()).thenReturn(null);
        lenient().when(plan.getId()).thenReturn(planId);
        return plan;
    }

    private void stubEditableContext() {
        Booking booking = confirmedBooking();
        OperationPlan plan = unlockedPlan();
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
    }

    @Test
    void createRejectsMissingBooking() {
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(bookingId, new UpsertRosterStudentRequest(), UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Booking is not available");
    }

    @Test
    void createRejectsNonConfirmedBooking() {
        Booking booking = mock(Booking.class);
        when(booking.getStatus()).thenReturn(BookingStatus.DRAFT);
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.create(bookingId, new UpsertRosterStudentRequest(), UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("after booking confirmation");
    }

    @Test
    void createRejectsMissingOperationPlan() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(bookingId, new UpsertRosterStudentRequest(), UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Operation plan not found for booking");
    }

    @Test
    void createRejectsLockedRoster() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        OperationPlan plan = mock(OperationPlan.class);
        when(plan.getRosterLockedAt()).thenReturn(Instant.now());
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));

        assertThatThrownBy(() -> service.create(bookingId, new UpsertRosterStudentRequest(), UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("locked and can no longer be changed");
    }

    @Test
    void createRejectsInvalidDateOfBirth() {
        stubEditableContext();
        when(studentRepository.findMaxRowNumberByOperationPlanId(planId)).thenReturn(null);

        // request with no dateOfBirth -> parseDateOfBirth throws before any persistence
        assertThatThrownBy(() -> service.create(bookingId, new UpsertRosterStudentRequest(), UUID.randomUUID()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Date of birth is required");
    }

    @Test
    void updateRejectsMissingStudent() {
        stubEditableContext();
        when(studentRepository.findByIdAndOperationPlan_Id(studentId, planId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(bookingId, studentId, new UpsertRosterStudentRequest()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Roster student not found");
    }

    @Test
    void updateRejectsNonActiveStudent() {
        stubEditableContext();
        BookingRosterStudent existing = mock(BookingRosterStudent.class);
        when(existing.getRosterStatus()).thenReturn(RosterStatus.DELETED);
        when(studentRepository.findByIdAndOperationPlan_Id(studentId, planId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update(bookingId, studentId, new UpsertRosterStudentRequest()))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Only ACTIVE students can be updated");
    }

    @Test
    void softDeleteRejectsMissingStudent() {
        stubEditableContext();
        when(studentRepository.findByIdAndOperationPlan_Id(studentId, planId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.softDelete(bookingId, studentId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Roster student not found");
    }
}

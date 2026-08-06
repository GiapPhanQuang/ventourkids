package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.service.FaceEnrollmentStatusQuery;
import com.ventourkids.features.roster.dto.RosterStudentPageResponse;
import com.ventourkids.features.roster.dto.RosterStudentResponse;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link RosterStudentQueryService} — đọc danh sách/chi tiết học sinh: rỗng khi chưa có
 * operation plan, ghép xe + trạng thái khuôn mặt, và tra cứu theo hash SĐT khi query giống số.
 */
@ExtendWith(MockitoExtension.class)
class RosterStudentQueryServiceTest {

    @Mock private BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock private StudentIdentityService studentIdentityService;
    @Mock private FaceEnrollmentStatusQuery faceEnrollmentStatusQuery;

    private RosterStudentQueryService service;

    private final UUID bookingId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RosterStudentQueryService(
                bookingRosterStudentRepository, operationPlanRepository, vehicleRosterRepository,
                studentIdentityService, faceEnrollmentStatusQuery);
    }

    private OperationPlan plan() {
        OperationPlan plan = org.mockito.Mockito.mock(OperationPlan.class);
        when(plan.getId()).thenReturn(planId);
        return plan;
    }

    private BookingRosterStudent student() {
        BookingRosterStudent student = org.mockito.Mockito.mock(BookingRosterStudent.class);
        when(student.getId()).thenReturn(studentId);
        RosterImportBatch batch = org.mockito.Mockito.mock(RosterImportBatch.class);
        when(batch.getId()).thenReturn(UUID.randomUUID());
        when(student.getImportBatch()).thenReturn(batch);
        return student;
    }

    private OperationVehicleRoster vehicleAssignment() {
        OperationVehicleRoster assignment = org.mockito.Mockito.mock(OperationVehicleRoster.class);
        when(assignment.getRosterStudentId()).thenReturn(studentId);
        when(assignment.getOperationVehicleId()).thenReturn(vehicleId);
        return assignment;
    }

    @Test
    void listReturnsEmptyPageWhenBookingHasNoOperationPlan() {
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());

        RosterStudentPageResponse response = service.list(bookingId, null, null, null, 0, 0);

        assertThat(response.content()).isEmpty();
        assertThat(response.size()).isEqualTo(50); // size<=0 -> DEFAULT_PAGE_SIZE
        verify(bookingRosterStudentRepository, never())
                .searchInternalPage(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listMapsVehicleAndFaceStatusAndResolvesPhoneHash() {
        OperationPlan plan = plan();
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(studentIdentityService.phoneLookupHash("0912345678")).thenReturn("phone-hash");
        BookingRosterStudent student = student();
        OperationVehicleRoster assignment = vehicleAssignment();
        when(bookingRosterStudentRepository.searchInternalPage(eq(planId), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(student), PageRequest.of(0, 50), 1));
        when(vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(assignment));
        when(faceEnrollmentStatusQuery.statusesFor(any())).thenReturn(Map.of(studentId, "ACTIVE"));
        when(bookingRosterStudentRepository.findDistinctClassNames(eq(planId), any())).thenReturn(List.of("4A"));
        when(bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE))
                .thenReturn(1L);
        when(faceEnrollmentStatusQuery.countEnrolledActive(planId)).thenReturn(1L);

        RosterStudentPageResponse response =
                service.list(bookingId, RosterStatus.ACTIVE, null, "0912345678", 0, 50);

        assertThat(response.content()).hasSize(1);
        RosterStudentResponse row = response.content().get(0);
        assertThat(row.id()).isEqualTo(studentId);
        assertThat(row.operationVehicleId()).isEqualTo(vehicleId);
        assertThat(row.faceEnrollmentStatus()).isEqualTo("ACTIVE");
        assertThat(response.totalElements()).isEqualTo(1);
        assertThat(response.totalActive()).isEqualTo(1);
        assertThat(response.faceEnrolledCount()).isEqualTo(1);
        assertThat(response.classNames()).containsExactly("4A");
        verify(studentIdentityService).phoneLookupHash("0912345678");
    }

    @Test
    void getDetailThrowsWhenPlanMissing() {
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDetail(bookingId, studentId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Roster student not found");
    }

    @Test
    void getDetailThrowsWhenStudentMissing() {
        OperationPlan plan = plan();
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(bookingRosterStudentRepository.findByIdAndOperationPlan_Id(studentId, planId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDetail(bookingId, studentId))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Roster student not found");
    }

    @Test
    void getDetailReturnsStudentWithVehicleAndFaceStatus() {
        OperationPlan plan = plan();
        BookingRosterStudent student = student();
        OperationVehicleRoster assignment = vehicleAssignment();
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(bookingRosterStudentRepository.findByIdAndOperationPlan_Id(studentId, planId))
                .thenReturn(Optional.of(student));
        when(vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(assignment));
        when(faceEnrollmentStatusQuery.statusFor(studentId)).thenReturn("ENROLLING");

        RosterStudentResponse response = service.getDetail(bookingId, studentId);

        assertThat(response.id()).isEqualTo(studentId);
        assertThat(response.operationVehicleId()).isEqualTo(vehicleId);
        assertThat(response.faceEnrollmentStatus()).isEqualTo("ENROLLING");
    }

    @Test
    void listSpecialNotesReturnsEmptyWhenNoPlan() {
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());

        assertThat(service.listSpecialNotes(bookingId)).isEmpty();
    }
}

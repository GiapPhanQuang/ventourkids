package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.AuthorizationRecordResponse;
import com.ventourkids.features.authorization.entity.AuthorizationRecord;
import com.ventourkids.features.authorization.entity.AuthorizationScope;
import com.ventourkids.features.authorization.repository.AuthorizationRecordRepository;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link AuthorizationRecordService} — ghi/đọc đồng ý (consent) khuôn mặt của phụ huynh.
 */
@ExtendWith(MockitoExtension.class)
class AuthorizationRecordServiceTest {

    @Mock private AuthorizationRecordRepository authorizationRecordRepository;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;

    private AuthorizationRecordService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID parentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new AuthorizationRecordService(authorizationRecordRepository, operationPlanRepository,
                bookingRepository, bookingRosterStudentRepository, schoolRepresentativeProfileRepository);
    }

    private OperationPlan plan() {
        OperationPlan p = new OperationPlan();
        p.setId(planId);
        return p;
    }

    private AuthorizationRecord faceRecord(boolean authorized) {
        AuthorizationRecord r = new AuthorizationRecord();
        r.setOperationPlanId(planId);
        r.setRosterStudentId(studentId);
        r.setScope(AuthorizationScope.FACE_ATTENDANCE);
        r.setAuthorized(authorized);
        return r;
    }

    private void studentInPlan() {
        when(bookingRosterStudentRepository.existsById(studentId)).thenReturn(true);
        when(bookingRosterStudentRepository.existsByIdAndOperationPlan_Id(studentId, planId)).thenReturn(true);
    }

    @Test
    void listActive_planNotFound_throws() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.empty());
        assertThat(assertThrows(AppException.class, () -> service.listActive(planId, null)).getCode())
                .isEqualTo("OPPLAN_NOT_FOUND");
    }

    @Test
    void listActive_allByPlan_whenStudentNull() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan()));
        when(authorizationRecordRepository.findAllActiveByPlan(planId)).thenReturn(List.of(faceRecord(true)));

        List<AuthorizationRecordResponse> result = service.listActive(planId, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).scope()).isEqualTo(AuthorizationScope.FACE_ATTENDANCE);
    }

    @Test
    void listActive_byStudent_whenStudentProvided() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan()));
        when(authorizationRecordRepository.findActiveByPlanAndStudent(planId, studentId))
                .thenReturn(List.of(faceRecord(false)));

        assertThat(service.listActive(planId, studentId)).hasSize(1);
    }

    @Test
    void recordParentFaceConsent_studentNotFound_throws() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan()));
        when(bookingRosterStudentRepository.existsById(studentId)).thenReturn(false);

        assertThat(assertThrows(AppException.class,
                () -> service.recordParentFaceConsent(planId, studentId, parentId, true, null)).getCode())
                .isEqualTo("AUTHZ_STUDENT_NOT_FOUND");
    }

    @Test
    void recordParentFaceConsent_studentNotInPlan_throws() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan()));
        when(bookingRosterStudentRepository.existsById(studentId)).thenReturn(true);
        when(bookingRosterStudentRepository.existsByIdAndOperationPlan_Id(studentId, planId)).thenReturn(false);

        assertThat(assertThrows(AppException.class,
                () -> service.recordParentFaceConsent(planId, studentId, parentId, true, null)).getCode())
                .isEqualTo("AUTHZ_STUDENT_NOT_IN_PLAN");
    }

    @Test
    void recordParentFaceConsent_success_supersedesAndSaves() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan()));
        studentInPlan();
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class))).thenAnswer(i -> i.getArgument(0));

        AuthorizationRecordResponse response =
                service.recordParentFaceConsent(planId, studentId, parentId, true, "ok trong app");

        assertThat(response.scope()).isEqualTo(AuthorizationScope.FACE_ATTENDANCE);
        assertThat(response.authorized()).isTrue();
        assertThat(response.confirmedBy()).isEqualTo(parentId);
        verify(authorizationRecordRepository).supersedeActive(
                eq(planId), eq(studentId), eq(AuthorizationScope.FACE_ATTENDANCE), any());
    }

    @Test
    void recordParentTripConsents_authorizedWhenScopeTrue() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan()));
        studentInPlan();
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class))).thenAnswer(i -> i.getArgument(0));

        List<AuthorizationRecordResponse> result = service.recordParentTripConsents(
                planId, studentId, parentId, "2026-06-22-v1", Map.of("FACE_ATTENDANCE", true));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).authorized()).isTrue();
        verify(authorizationRecordRepository).flush();
    }

    @Test
    void recordParentTripConsents_declinedWhenScopeMissing() {
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan()));
        studentInPlan();
        when(authorizationRecordRepository.save(any(AuthorizationRecord.class))).thenAnswer(i -> i.getArgument(0));

        List<AuthorizationRecordResponse> result = service.recordParentTripConsents(
                planId, studentId, parentId, "2026-06-22-v1", Map.of());

        assertThat(result.get(0).authorized()).isFalse();
    }
}

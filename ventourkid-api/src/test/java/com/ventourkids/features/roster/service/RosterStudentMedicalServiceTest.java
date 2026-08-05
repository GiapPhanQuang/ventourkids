package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterStudentMedicalResponse;
import com.ventourkids.features.roster.dto.UpsertRosterMedicalRequest;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.MedicalSeverity;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.entity.RosterStudentMedical;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterStudentMedicalRepository;
import com.ventourkids.features.roster.service.RosterStudentMedicalService.ImportMedicalRow;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link RosterStudentMedicalService} — upsert hồ sơ y tế + parse severity từ import.
 */
@ExtendWith(MockitoExtension.class)
class RosterStudentMedicalServiceTest {

    @Mock private RosterStudentMedicalRepository medicalRepository;
    @Mock private BookingRosterStudentRepository studentRepository;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private OperationVehicleRosterRepository vehicleRosterRepository;

    private RosterStudentMedicalService service;

    private final UUID studentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RosterStudentMedicalService(
                medicalRepository, studentRepository, operationPlanRepository, vehicleRosterRepository);
    }

    private BookingRosterStudent activeStudent() {
        BookingRosterStudent s = mock(BookingRosterStudent.class);
        when(s.getRosterStatus()).thenReturn(RosterStatus.ACTIVE);
        return s;
    }

    private UpsertRosterMedicalRequest request(MedicalSeverity severity, String foodAllergies) {
        return new UpsertRosterMedicalRequest(null, severity, foodAllergies, null, null, null, null, null);
    }

    @Test
    void upsert_studentNotFound_throws() {
        when(studentRepository.findById(studentId)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> service.upsert(studentId, request(MedicalSeverity.LOW, null), UUID.randomUUID()));
        assertThat(ex.getCode()).isEqualTo("ROSTER_STUDENT_NOT_FOUND");
    }

    @Test
    void upsert_inactiveStudent_throws() {
        BookingRosterStudent s = mock(BookingRosterStudent.class);
        when(s.getRosterStatus()).thenReturn(RosterStatus.DELETED);
        when(studentRepository.findById(studentId)).thenReturn(Optional.of(s));

        AppException ex = assertThrows(AppException.class,
                () -> service.upsert(studentId, request(MedicalSeverity.LOW, null), UUID.randomUUID()));
        assertThat(ex.getCode()).isEqualTo("ROSTER_STUDENT_INACTIVE");
    }

    @Test
    void upsert_success_savesInferredConditionAndReturns() {
        BookingRosterStudent s = activeStudent();
        when(studentRepository.findById(studentId)).thenReturn(Optional.of(s));
        when(medicalRepository.findById(studentId)).thenReturn(Optional.empty());
        when(medicalRepository.save(any(RosterStudentMedical.class))).thenAnswer(i -> i.getArgument(0));

        RosterStudentMedicalResponse response =
                service.upsert(studentId, request(MedicalSeverity.CRITICAL, "đậu phộng"), UUID.randomUUID());

        assertThat(response.severity()).isEqualTo(MedicalSeverity.CRITICAL);
        assertThat(response.hasMedicalCondition()).isTrue(); // suy ra từ severity != NONE / có dị ứng
        verify(medicalRepository).save(any(RosterStudentMedical.class));
    }

    @Test
    void upsertBatchFromImport_allBlank_noSave() {
        service.upsertBatchFromImport(
                List.of(new ImportMedicalRow(studentId, "  ", "", null)), UUID.randomUUID());

        verify(medicalRepository, never()).saveAll(any());
    }

    @Test
    void upsertBatchFromImport_parsesVietnameseCriticalSeverity() {
        when(medicalRepository.findByRosterStudentIdIn(anySet())).thenReturn(List.of());

        service.upsertBatchFromImport(
                List.of(new ImportMedicalRow(studentId, null, "nguy hiểm", null)), UUID.randomUUID());

        assertThat(savedFirst().getSeverity()).isEqualTo(MedicalSeverity.CRITICAL);
    }

    @Test
    void upsertBatchFromImport_foodAllergyWithoutSeverity_defaultsMedium() {
        when(medicalRepository.findByRosterStudentIdIn(anySet())).thenReturn(List.of());

        service.upsertBatchFromImport(
                List.of(new ImportMedicalRow(studentId, "đậu phộng", null, null)), UUID.randomUUID());

        RosterStudentMedical saved = savedFirst();
        assertThat(saved.getSeverity()).isEqualTo(MedicalSeverity.MEDIUM);
        assertThat(saved.isHasMedicalCondition()).isTrue();
    }

    @Test
    void countCriticalWithFoodAllergy_delegatesToRepository() {
        UUID planId = UUID.randomUUID();
        when(medicalRepository.countByPlanAndSeverityWithFoodAllergy(planId, MedicalSeverity.CRITICAL))
                .thenReturn(3L);

        assertThat(service.countCriticalWithFoodAllergy(planId)).isEqualTo(3L);
    }

    @SuppressWarnings("unchecked")
    private RosterStudentMedical savedFirst() {
        ArgumentCaptor<List<RosterStudentMedical>> captor = ArgumentCaptor.forClass(List.class);
        verify(medicalRepository).saveAll(captor.capture());
        return captor.getValue().get(0);
    }
}

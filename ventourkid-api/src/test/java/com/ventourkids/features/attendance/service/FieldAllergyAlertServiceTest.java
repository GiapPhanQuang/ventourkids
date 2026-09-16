package com.ventourkids.features.attendance.service;

import com.ventourkids.features.attendance.dto.FieldAllergyAlertResponse;
import com.ventourkids.features.attendance.repository.FieldAllergyAlertJdbcRepository;
import com.ventourkids.features.attendance.repository.FieldAllergyAlertJdbcRepository.VehicleStudentRow;
import com.ventourkids.features.roster.entity.MedicalSeverity;
import com.ventourkids.features.roster.entity.RosterStudentMedical;
import com.ventourkids.features.roster.repository.RosterStudentMedicalRepository;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FieldAllergyAlertServiceTest {

    @Mock
    private FieldAllergyAlertJdbcRepository fieldAllergyAlertJdbcRepository;
    @Mock
    private RosterStudentMedicalRepository medicalRepository;
    @Mock
    private RosterStudentNameResolver rosterStudentNameResolver;

    @InjectMocks
    private FieldAllergyAlertService service;

    @Test
    void listForAssignedVehiclesPassesPlanIdThenActorIdToVehicleLookup() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        when(fieldAllergyAlertJdbcRepository.findAssignedVehicleIds(planId, actorId))
                .thenReturn(List.of(vehicleId));
        when(fieldAllergyAlertJdbcRepository.findStudentsOnVehicles(planId, List.of(vehicleId)))
                .thenReturn(List.of(new VehicleStudentRow(studentId, "1A", vehicleId, "Xe 01")));

        RosterStudentMedical medical = new RosterStudentMedical();
        medical.setRosterStudentId(studentId);
        medical.setFoodAllergies("Hải sản");
        medical.setSeverity(MedicalSeverity.CRITICAL);
        when(medicalRepository.findByRosterStudentIdIn(List.of(studentId))).thenReturn(List.of(medical));
        when(rosterStudentNameResolver.resolveByRosterStudentIds(java.util.Set.of(studentId)))
                .thenReturn(Map.of(studentId, "Nguyen Van A"));

        List<FieldAllergyAlertResponse> alerts = service.listForAssignedVehicles(actorId, planId);

        verify(fieldAllergyAlertJdbcRepository).findAssignedVehicleIds(eq(planId), eq(actorId));
        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).foodAllergies()).isEqualTo("Hải sản");
        assertThat(alerts.get(0).fullName()).isEqualTo("Nguyen Van A");
    }

    @Test
    void listForAssignedVehiclesReturnsEmptyWhenNoAssignedVehicles() {
        UUID actorId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        when(fieldAllergyAlertJdbcRepository.findAssignedVehicleIds(planId, actorId)).thenReturn(List.of());

        assertThat(service.listForAssignedVehicles(actorId, planId)).isEmpty();
        verify(fieldAllergyAlertJdbcRepository).findAssignedVehicleIds(eq(planId), eq(actorId));
    }
}

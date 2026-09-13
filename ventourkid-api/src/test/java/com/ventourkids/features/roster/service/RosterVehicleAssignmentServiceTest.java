package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RosterVehicleAssignmentServiceTest {

    private final OperationVehicleRepository vehicleRepository = mock(OperationVehicleRepository.class);
    private final OperationVehicleRosterRepository vehicleRosterRepository =
            mock(OperationVehicleRosterRepository.class);
    private final BookingRosterStudentRepository rosterStudentRepository =
            mock(BookingRosterStudentRepository.class);
    private final BookingRosterAccompanyingRepository accompanyingRepository =
            mock(BookingRosterAccompanyingRepository.class);

    private RosterVehicleAssignmentService service;
    private UUID planId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        service = new RosterVehicleAssignmentService(
                vehicleRepository, vehicleRosterRepository, rosterStudentRepository, accompanyingRepository);
        planId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of());
        when(vehicleRepository.saveAll(anyCollection())).thenAnswer(inv -> {
            Iterable<OperationVehicle> vehicles = inv.getArgument(0);
            for (OperationVehicle v : vehicles) {
                if (v.getId() == null) {
                    v.setId(UUID.randomUUID());
                }
            }
            return vehicles;
        });
        when(vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(planId)).thenReturn(List.of());
        when(vehicleRosterRepository.saveAll(anyCollection())).thenAnswer(inv -> inv.getArgument(0));
        when(rosterStudentRepository.findActiveClassKeysByOperationPlanId(eq(planId), eq(RosterStatus.ACTIVE)))
                .thenReturn(List.of());
    }

    @Test
    void applyFromImport_createsVehiclesAndAssignsStudents() {
        UUID studentId = UUID.randomUUID();

        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(new RosterVehicleAssignmentService.LabeledPerson(
                        studentId, "Xe Số 01: Lớp 1B+1C")),
                List.of(),
                List.of());

        assertThat(result.vehiclesCreated()).isEqualTo(1);
        assertThat(result.vehicleAssignmentsApplied()).isEqualTo(1);
        ArgumentCaptor<Iterable<OperationVehicle>> vehicleCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(vehicleRepository).saveAll(vehicleCaptor.capture());
        OperationVehicle saved = vehicleCaptor.getValue().iterator().next();
        assertThat(saved.getExternalLabel()).isEqualTo("Xe số 01");
        assertThat(saved.getVehicleType()).isEqualTo("Xe 45 chỗ");
        verify(vehicleRosterRepository).saveAll(anyCollection());
    }

    @Test
    void applyFromImport_idempotentEnsure_reusesExistingExternalLabel() {
        OperationVehicle existing = new OperationVehicle();
        existing.setId(UUID.randomUUID());
        existing.setOperationPlanId(planId);
        existing.setExternalLabel("Xe số 01");
        existing.setVehicleType("Xe 45 chỗ");
        existing.setSeatCapacity(45);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of(existing));
        UUID studentId = UUID.randomUUID();

        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(new RosterVehicleAssignmentService.LabeledPerson(studentId, "Xe Số 01")),
                List.of(),
                List.of());

        assertThat(result.vehiclesCreated()).isZero();
        assertThat(result.vehicleAssignmentsApplied()).isEqualTo(1);
        verify(vehicleRepository, never()).saveAll(anyCollection());
        assertThat(existing.getVehicleType()).isEqualTo("Xe 45 chỗ");
        assertThat(existing.getSeatCapacity()).isEqualTo(45);
    }

    @Test
    void applyFromImport_updatesExistingVehicleTypeAndCapacityFromFile() {
        OperationVehicle existing = new OperationVehicle();
        existing.setId(UUID.randomUUID());
        existing.setOperationPlanId(planId);
        existing.setExternalLabel("Xe số 01");
        existing.setVehicleType("Xe 45 chỗ");
        existing.setSeatCapacity(45);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)).thenReturn(List.of(existing));
        UUID studentId = UUID.randomUUID();

        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(new RosterVehicleAssignmentService.LabeledPerson(
                        studentId, "Xe Số 01", "Xe 16 chỗ")),
                List.of(),
                List.of());

        assertThat(result.vehiclesCreated()).isZero();
        assertThat(result.vehiclesRemoved()).isZero();
        assertThat(existing.getVehicleType()).isEqualTo("Xe 16 chỗ");
        assertThat(existing.getSeatCapacity()).isEqualTo(16);
        verify(vehicleRepository).saveAll(anyCollection());
    }

    @Test
    void applyFromImport_noLabels_createsNothing() {
        var result = service.applyFromImport(planId, actorId, List.of(), List.of(), List.of());
        assertThat(result.vehiclesCreated()).isZero();
        assertThat(result.vehicleAssignmentsApplied()).isZero();
        verify(vehicleRepository, never()).saveAll(anyCollection());
    }

    @Test
    void applyFromImport_classMappings_assignsActiveStudentsNotAlreadyLabeled() {
        UUID labeledStudentId = UUID.randomUUID();
        UUID unlabeledStudentId = UUID.randomUUID();
        BookingRosterStudentRepository.ActiveClassKey unlabeled =
                mock(BookingRosterStudentRepository.ActiveClassKey.class);
        when(unlabeled.getId()).thenReturn(unlabeledStudentId);
        when(unlabeled.getClassName()).thenReturn("3A");
        when(rosterStudentRepository.findActiveClassKeysByOperationPlanId(planId, RosterStatus.ACTIVE))
                .thenReturn(List.of(unlabeled));

        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(new RosterVehicleAssignmentService.LabeledPerson(
                        labeledStudentId, "Xe Số 01")),
                List.of(),
                List.of(new RosterVehicleAssignmentService.ClassVehicleMapping(
                        "3A; 3B", "Xe số 02", "Xe 29 chỗ")));

        assertThat(result.vehiclesCreated()).isEqualTo(2);
        assertThat(result.vehicleAssignmentsApplied()).isGreaterThanOrEqualTo(2);
        verify(vehicleRosterRepository).saveAll(anyCollection());
    }

    @Test
    void applyFromImport_assignsAccompanyingByLabel() {
        UUID adultId = UUID.randomUUID();
        BookingRosterAccompanying adult = mock(BookingRosterAccompanying.class);
        when(adult.getId()).thenReturn(adultId);
        when(adult.getOperationVehicleId()).thenReturn(null);
        when(accompanyingRepository.findAllById(anyCollection())).thenReturn(List.of(adult));
        when(accompanyingRepository.saveAll(anyCollection())).thenAnswer(inv -> inv.getArgument(0));

        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(),
                List.of(new RosterVehicleAssignmentService.LabeledPerson(adultId, "Xe Số 03")),
                List.of());

        assertThat(result.vehiclesCreated()).isEqualTo(1);
        assertThat(result.vehicleAssignmentsApplied()).isEqualTo(1);
        verify(adult).setOperationVehicleId(any(UUID.class));
        verify(accompanyingRepository).saveAll(anyCollection());
    }

    @Test
    void applyFromImport_unrecognizedLabel_addsWarning() {
        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(new RosterVehicleAssignmentService.LabeledPerson(
                        UUID.randomUUID(), "Xe vip vàng")),
                List.of(),
                List.of());

        assertThat(result.vehiclesCreated()).isZero();
        assertThat(result.vehicleLabelWarnings()).isNotEmpty();
    }

    @Test
    void applyFromImport_prunesVehiclesMissingFromFile() {
        OperationVehicle keep = new OperationVehicle();
        keep.setId(UUID.randomUUID());
        keep.setOperationPlanId(planId);
        keep.setExternalLabel("Xe số 01");
        keep.setVehicleType("Xe 45 chỗ");

        OperationVehicle dropLabeled = new OperationVehicle();
        dropLabeled.setId(UUID.randomUUID());
        dropLabeled.setOperationPlanId(planId);
        dropLabeled.setExternalLabel("Xe số 02");
        dropLabeled.setVehicleType("Xe 45 chỗ");

        OperationVehicle dropManual = new OperationVehicle();
        dropManual.setId(UUID.randomUUID());
        dropManual.setOperationPlanId(planId);
        dropManual.setVehicleType("Xe limosine");

        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId))
                .thenReturn(List.of(keep, dropLabeled, dropManual));
        when(accompanyingRepository.findByOperationPlan_Id(planId)).thenReturn(List.of());

        UUID studentId = UUID.randomUUID();
        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(new RosterVehicleAssignmentService.LabeledPerson(studentId, "Xe Số 01")),
                List.of(),
                List.of());

        assertThat(result.vehiclesCreated()).isZero();
        assertThat(result.vehiclesRemoved()).isEqualTo(2);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<OperationVehicle>> deleteCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(vehicleRepository).deleteAll(deleteCaptor.capture());
        List<OperationVehicle> deleted = new java.util.ArrayList<>();
        deleteCaptor.getValue().forEach(deleted::add);
        assertThat(deleted).extracting(OperationVehicle::getId)
                .containsExactlyInAnyOrder(dropLabeled.getId(), dropManual.getId());
    }

    @Test
    void applyFromImport_usesVehicleTypeFromStudentRow() {
        UUID studentId = UUID.randomUUID();

        var result = service.applyFromImport(
                planId,
                actorId,
                List.of(new RosterVehicleAssignmentService.LabeledPerson(
                        studentId, "Xe Số 02", "Xe 29 chỗ")),
                List.of(),
                List.of());

        assertThat(result.vehiclesCreated()).isEqualTo(1);
        ArgumentCaptor<Iterable<OperationVehicle>> vehicleCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(vehicleRepository).saveAll(vehicleCaptor.capture());
        OperationVehicle saved = vehicleCaptor.getValue().iterator().next();
        assertThat(saved.getExternalLabel()).isEqualTo("Xe số 02");
        assertThat(saved.getVehicleType()).isEqualTo("Xe 29 chỗ");
        assertThat(saved.getSeatCapacity()).isEqualTo(29);
    }
}

package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationVehicleRosterRepository extends JpaRepository<OperationVehicleRoster, UUID> {
    Optional<OperationVehicleRoster> findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
            UUID operationPlanId, UUID rosterStudentId);

    long countByOperationVehicleIdAndActiveTrue(UUID operationVehicleId);

    long countByOperationPlanIdAndActiveTrue(UUID operationPlanId);

    List<OperationVehicleRoster> findByOperationPlanIdAndActiveTrue(UUID operationPlanId);

    @Query("""
            select count(student.id)
              from BookingRosterStudent student
             where student.operationPlan.id = :operationPlanId
               and student.rosterStatus in (
                    com.ventourkids.features.roster.entity.RosterStatus.ACTIVE,
                    com.ventourkids.features.roster.entity.RosterStatus.ANONYMIZED
               )
               and student.id not in (
                    select assignment.rosterStudentId
                      from OperationVehicleRoster assignment
                     where assignment.operationPlanId = :operationPlanId
                       and assignment.active = true
               )
            """)
    long countUnassignedActiveStudents(UUID operationPlanId);

    @Query("""
            select assignment.rosterStudentId
              from OperationVehicleRoster assignment
             where assignment.operationPlanId = :operationPlanId
               and assignment.active = true
               and assignment.rosterStudentId in :rosterStudentIds
            """)
    List<UUID> findAssignedStudentIds(UUID operationPlanId, Collection<UUID> rosterStudentIds);
}

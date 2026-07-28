package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.MedicalSeverity;
import com.ventourkids.features.roster.entity.RosterStudentMedical;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface RosterStudentMedicalRepository extends JpaRepository<RosterStudentMedical, UUID> {

    List<RosterStudentMedical> findByRosterStudentIdIn(Collection<UUID> rosterStudentIds);

    @Query("""
            SELECT m FROM RosterStudentMedical m, BookingRosterStudent s
            WHERE s.id = m.rosterStudentId
              AND s.operationPlan.id = :planId
              AND s.rosterStatus = com.ventourkids.features.roster.entity.RosterStatus.ACTIVE
              AND (
                    m.severity <> com.ventourkids.features.roster.entity.MedicalSeverity.NONE
                 OR m.hasMedicalCondition = true
                 OR m.foodAllergiesEncrypted IS NOT NULL
                 OR m.dietaryRestrictionsEncrypted IS NOT NULL
                 OR m.emergencyNoteEncrypted IS NOT NULL
              )
            """)
    List<RosterStudentMedical> findFlaggedByOperationPlanId(@Param("planId") UUID planId);

    @Query("""
            SELECT COUNT(m) FROM RosterStudentMedical m, BookingRosterStudent s
            WHERE s.id = m.rosterStudentId
              AND s.operationPlan.id = :planId
              AND s.rosterStatus = com.ventourkids.features.roster.entity.RosterStatus.ACTIVE
              AND m.severity = :severity
              AND m.foodAllergiesEncrypted IS NOT NULL
            """)
    long countByPlanAndSeverityWithFoodAllergy(
            @Param("planId") UUID planId,
            @Param("severity") MedicalSeverity severity);
}

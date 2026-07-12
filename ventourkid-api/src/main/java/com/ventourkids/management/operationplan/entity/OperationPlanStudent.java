package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "operation_plan_students",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_operation_plan_students_plan_roster",
                columnNames = {"operation_plan_id", "roster_student_id"}))
public class OperationPlanStudent {
    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "roster_student_id", nullable = false)
    private UUID rosterStudentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "participation_status", nullable = false, length = 32)
    private OperationPlanStudentParticipationStatus participationStatus =
            OperationPlanStudentParticipationStatus.REGISTERED;

    @Column(name = "group_id")
    private UUID groupId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}

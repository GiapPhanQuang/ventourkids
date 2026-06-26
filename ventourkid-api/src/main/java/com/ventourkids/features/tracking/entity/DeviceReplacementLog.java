package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "device_replacement_logs")
public class DeviceReplacementLog {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID oldAssignmentId;

    @Column(nullable = false)
    private UUID newAssignmentId;

    private UUID actorAccountId;

    @Column(nullable = false)
    private String reason;

    @Column(nullable = false)
    private Instant replacedAt = Instant.now();

    public UUID getId() {
        return id;
    }

    public void setOldAssignmentId(UUID oldAssignmentId) {
        this.oldAssignmentId = oldAssignmentId;
    }

    public void setNewAssignmentId(UUID newAssignmentId) {
        this.newAssignmentId = newAssignmentId;
    }

    public void setActorAccountId(UUID actorAccountId) {
        this.actorAccountId = actorAccountId;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}

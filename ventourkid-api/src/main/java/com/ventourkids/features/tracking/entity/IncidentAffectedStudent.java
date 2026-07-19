package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "incident_affected_students")
@IdClass(IncidentAffectedStudent.Key.class)
public class IncidentAffectedStudent {
    @Id private UUID incidentId;
    @Id private UUID rosterStudentId;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    public UUID getIncidentId() { return incidentId; }
    public void setIncidentId(UUID value) { incidentId = value; }
    public UUID getRosterStudentId() { return rosterStudentId; }
    public void setRosterStudentId(UUID value) { rosterStudentId = value; }

    public record Key(UUID incidentId, UUID rosterStudentId) implements Serializable {
        public Key() { this(null, null); }
    }
}

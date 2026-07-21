package com.ventourkids.features.incident.repository;

import com.ventourkids.features.incident.entity.IncidentEvidence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * JPA repository for {@link IncidentEvidence} (UC-INC-02, BR-59).
 */
public interface IncidentEvidenceRepository extends JpaRepository<IncidentEvidence, UUID> {

    /** All evidence items for a specific incident, oldest first. */
    List<IncidentEvidence> findByIncidentIdOrderByUploadedAtAsc(UUID incidentId);
}

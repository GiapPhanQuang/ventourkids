package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.DataAnonymizationRequest;
import com.ventourkids.features.identity.entity.AnonymizationRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DataAnonymizationRequestRepository extends JpaRepository<DataAnonymizationRequest, UUID> {
    long countByStatus(AnonymizationRequestStatus status);
}

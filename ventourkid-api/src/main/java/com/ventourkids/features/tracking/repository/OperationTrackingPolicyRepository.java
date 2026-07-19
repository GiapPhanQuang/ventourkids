package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationTrackingPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OperationTrackingPolicyRepository extends JpaRepository<OperationTrackingPolicy, UUID> {
}


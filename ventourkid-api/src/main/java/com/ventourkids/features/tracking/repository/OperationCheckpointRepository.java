package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import java.util.Collection;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface OperationCheckpointRepository extends JpaRepository<OperationCheckpoint, UUID> {
    List<OperationCheckpoint> findByOperationPlanIdOrderBySequenceNo(UUID operationPlanId);
    Optional<OperationCheckpoint> findByIdAndOperationPlanId(UUID id, UUID operationPlanId);
    List<OperationCheckpoint> findTop20ByLocationStatusInAndNextGeocodeAttemptAtLessThanEqualOrderByNextGeocodeAttemptAt(
            Collection<String> statuses, Instant nextAttemptAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select checkpoint from OperationCheckpoint checkpoint where checkpoint.id = :id")
    Optional<OperationCheckpoint> findLockedById(@Param("id") UUID id);
}


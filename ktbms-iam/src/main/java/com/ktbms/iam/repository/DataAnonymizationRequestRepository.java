package com.ktbms.iam.repository;

import com.ktbms.iam.domain.entity.DataAnonymizationRequest;
import com.ktbms.iam.domain.enums.AnonymizationRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DataAnonymizationRequestRepository extends JpaRepository<DataAnonymizationRequest, UUID> {

    List<DataAnonymizationRequest> findByTargetUserIdOrderByCreatedAtDesc(UUID targetUserId);

    Optional<DataAnonymizationRequest> findByTargetUserIdAndStatus(
        UUID targetUserId, AnonymizationRequestStatus status);

    boolean existsByTargetUserIdAndStatusIn(UUID targetUserId, List<AnonymizationRequestStatus> statuses);
}

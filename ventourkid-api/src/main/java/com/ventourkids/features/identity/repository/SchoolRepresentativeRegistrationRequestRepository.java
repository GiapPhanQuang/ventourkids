package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import com.ventourkids.features.identity.entity.SchoolRepresentativeRegistrationRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SchoolRepresentativeRegistrationRequestRepository extends JpaRepository<SchoolRepresentativeRegistrationRequest, UUID>, JpaSpecificationExecutor<SchoolRepresentativeRegistrationRequest> {
    List<SchoolRepresentativeRegistrationRequest> findByStatus(RegistrationRequestStatus status);

    Optional<SchoolRepresentativeRegistrationRequest> findFirstByAccount_IdAndStatus(
            UUID accountId,
            RegistrationRequestStatus status);
}

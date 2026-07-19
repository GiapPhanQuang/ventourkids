package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Collection;
import java.time.Instant;

public interface GpsDeviceCredentialRepository extends JpaRepository<GpsDeviceCredential, UUID> {
    Optional<GpsDeviceCredential> findByCredentialRefAndStatus(String credentialRef, DeviceCredentialStatus status);

    Optional<GpsDeviceCredential> findByCredentialRef(String credentialRef);

    List<GpsDeviceCredential> findByDeviceAndStatus(GpsDevice device, DeviceCredentialStatus status);
    List<GpsDeviceCredential> findByDeviceAndStatusIn(
            GpsDevice device, Collection<DeviceCredentialStatus> statuses);

    List<GpsDeviceCredential> findTop20ByBrokerSyncStatusInAndBrokerSyncNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            Collection<com.ventourkids.features.tracking.entity.BrokerSyncStatus> statuses,
            Instant nextAttemptAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select credential from GpsDeviceCredential credential "
            + "join fetch credential.device where credential.id = :id")
    Optional<GpsDeviceCredential> findLockedById(@Param("id") UUID id);
}

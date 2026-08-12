package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GpsDeviceCredentialRepository extends JpaRepository<GpsDeviceCredential, UUID> {
    Optional<GpsDeviceCredential> findByCredentialRef(String credentialRef);
    Optional<GpsDeviceCredential> findByMqttUsernameAndStatus(String mqttUsername, String status);
    List<GpsDeviceCredential> findByDeviceIdAndStatus(UUID deviceId, String status);
    Optional<GpsDeviceCredential> findByDeviceIdAndStatusAndCredentialRef(UUID deviceId, String status, String credentialRef);
    List<GpsDeviceCredential> findByDeviceId(UUID deviceId);

    @Query("""
            SELECT c FROM GpsDeviceCredential c
            WHERE c.brokerSyncStatus IN :statuses
              AND (c.brokerSyncNextAttemptAt IS NULL OR c.brokerSyncNextAttemptAt <= :now)
            ORDER BY c.createdAt ASC
            """)
    List<GpsDeviceCredential> findPendingBrokerSync(
            @Param("statuses") Collection<String> statuses,
            @Param("now") Instant now,
            Pageable pageable);
}

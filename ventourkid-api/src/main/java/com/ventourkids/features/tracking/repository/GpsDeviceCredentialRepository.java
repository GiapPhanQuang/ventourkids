package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GpsDeviceCredentialRepository extends JpaRepository<GpsDeviceCredential, UUID> {
    Optional<GpsDeviceCredential> findByCredentialRef(String credentialRef);
    List<GpsDeviceCredential> findByDeviceIdAndStatus(UUID deviceId, String status);
    Optional<GpsDeviceCredential> findByDeviceIdAndStatusAndCredentialRef(UUID deviceId, String status, String credentialRef);
    List<GpsDeviceCredential> findByDeviceId(UUID deviceId);
}

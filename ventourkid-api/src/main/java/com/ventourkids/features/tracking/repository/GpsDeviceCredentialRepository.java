package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GpsDeviceCredentialRepository extends JpaRepository<GpsDeviceCredential, UUID> {
    Optional<GpsDeviceCredential> findByCredentialRefAndStatus(String credentialRef, DeviceCredentialStatus status);

    List<GpsDeviceCredential> findByDeviceAndStatus(GpsDevice device, DeviceCredentialStatus status);
}

package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.DeviceCredentialProvisioningDto;
import com.ventourkids.features.tracking.dto.DeviceRegistrationRequest;
import com.ventourkids.features.tracking.dto.DeviceProvisioningResponse;
import com.ventourkids.features.tracking.dto.GpsDeviceDto;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class DeviceRegistryService {
    private static final String MQTT_TOPIC_PREFIX = "ventourkids/tracking/devices/";
    private static final String MQTT_TOPIC_SUFFIX = "/telemetry";

    private final GpsDeviceRepository gpsDeviceRepository;
    private final GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    private final DeviceCredentialGenerator credentialGenerator;
    private final DeviceCredentialCryptoService credentialCryptoService;
    private final TrackingAuditService trackingAuditService;

    public DeviceRegistryService(
            GpsDeviceRepository gpsDeviceRepository,
            GpsDeviceCredentialRepository gpsDeviceCredentialRepository,
            DeviceCredentialGenerator credentialGenerator,
            DeviceCredentialCryptoService credentialCryptoService,
            TrackingAuditService trackingAuditService) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.gpsDeviceCredentialRepository = gpsDeviceCredentialRepository;
        this.credentialGenerator = credentialGenerator;
        this.credentialCryptoService = credentialCryptoService;
        this.trackingAuditService = trackingAuditService;
    }

    @Transactional
    public DeviceProvisioningResponse register(DeviceRegistrationRequest request) {
        gpsDeviceRepository.findByDeviceCode(request.deviceCode())
                .ifPresent(existing -> {
                    throw new AppException(
                            TrackingErrorCodes.DEVICE_ALREADY_REGISTERED,
                            "GPS device is already registered",
                            HttpStatus.CONFLICT);
                });

        DeviceCredentialGenerator.GeneratedDeviceCredential generated = credentialGenerator.generate();
        GpsDevice device = new GpsDevice();
        device.setDeviceCode(request.deviceCode());
        device.setCredentialRef(generated.credentialRef());
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        device.setTrackerState(TrackerState.UNASSIGNED);
        GpsDevice saved = gpsDeviceRepository.save(device);
        gpsDeviceCredentialRepository.save(createCredential(saved, generated));
        trackingAuditService.record(null, null, "GPS_DEVICE_REGISTERED", saved.getId(), null, "ALLOWED");
        return response(saved, generated);
    }

    @Transactional(readOnly = true)
    public GpsDeviceDto getByDeviceCode(String deviceCode) {
        return GpsDeviceDto.from(findDevice(deviceCode));
    }

    @Transactional
    public DeviceProvisioningResponse rotateCredential(String deviceCode) {
        GpsDevice device = findDevice(deviceCode);
        Instant rotatedAt = Instant.now();
        gpsDeviceCredentialRepository.findByDeviceAndStatus(device, DeviceCredentialStatus.ACTIVE)
                .forEach(activeCredential -> {
                    activeCredential.setStatus(DeviceCredentialStatus.ROTATED);
                    activeCredential.setRotatedAt(rotatedAt);
                    gpsDeviceCredentialRepository.save(activeCredential);
                });
        gpsDeviceCredentialRepository.flush();

        DeviceCredentialGenerator.GeneratedDeviceCredential generated = credentialGenerator.generate();
        gpsDeviceCredentialRepository.save(createCredential(device, generated));
        device.setCredentialRef(generated.credentialRef());
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        GpsDevice saved = gpsDeviceRepository.save(device);
        trackingAuditService.record(null, null, "GPS_DEVICE_CREDENTIAL_ROTATED", saved.getId(), null, "ALLOWED");
        return response(saved, generated);
    }

    private GpsDevice findDevice(String deviceCode) {
        return gpsDeviceRepository.findByDeviceCode(deviceCode)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.DEVICE_NOT_FOUND,
                        "GPS device was not found",
                        HttpStatus.NOT_FOUND));
    }

    private GpsDeviceCredential createCredential(
            GpsDevice device,
            DeviceCredentialGenerator.GeneratedDeviceCredential generated) {
        GpsDeviceCredential credential = new GpsDeviceCredential();
        credential.setDevice(device);
        credential.setCredentialRef(generated.credentialRef());
        credential.setEncryptedSecret(credentialCryptoService.encrypt(generated.secret()));
        credential.setSecretHash(generated.secretHash());
        credential.setStatus(DeviceCredentialStatus.ACTIVE);
        return credential;
    }

    private DeviceProvisioningResponse response(
            GpsDevice device,
            DeviceCredentialGenerator.GeneratedDeviceCredential generated) {
        return new DeviceProvisioningResponse(
                GpsDeviceDto.from(device),
                new DeviceCredentialProvisioningDto(
                        generated.credentialRef(),
                        generated.secret(),
                        MQTT_TOPIC_PREFIX + device.getDeviceCode() + MQTT_TOPIC_SUFFIX));
    }
}

package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.DeviceCredentialProvisioningDto;
import com.ventourkids.features.tracking.dto.DeviceRegistrationRequest;
import com.ventourkids.features.tracking.dto.DeviceProvisioningResponse;
import com.ventourkids.features.tracking.dto.GpsDeviceDto;
import com.ventourkids.features.tracking.config.BrokerProvisioningProperties;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.entity.BrokerSyncStatus;
import com.ventourkids.features.tracking.entity.DeviceProvisioningStatus;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;

@Service
public class DeviceRegistryService {
    private static final String MQTT_TOPIC_PREFIX = "ventourkids/v1/devices/";
    private static final String MQTT_TOPIC_SUFFIX = "/telemetry";

    private final GpsDeviceRepository gpsDeviceRepository;
    private final GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    private final DeviceCredentialGenerator credentialGenerator;
    private final DeviceCredentialCryptoService credentialCryptoService;
    private final DeviceQrCodeService deviceQrCodeService;
    private final TrackingAuditPersistenceService trackingAuditService;
    private final BrokerProvisioningProperties brokerProvisioningProperties;
    private final String mqttBrokerUrl;

    @Autowired
    public DeviceRegistryService(
            GpsDeviceRepository gpsDeviceRepository,
            GpsDeviceCredentialRepository gpsDeviceCredentialRepository,
            DeviceCredentialGenerator credentialGenerator,
            DeviceCredentialCryptoService credentialCryptoService,
            DeviceQrCodeService deviceQrCodeService,
            TrackingAuditPersistenceService trackingAuditService,
            BrokerProvisioningProperties brokerProvisioningProperties,
            @org.springframework.beans.factory.annotation.Value("${spring.mqtt.tracking.broker-url:ssl://localhost:8883}")
            String mqttBrokerUrl) {
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.gpsDeviceCredentialRepository = gpsDeviceCredentialRepository;
        this.credentialGenerator = credentialGenerator;
        this.credentialCryptoService = credentialCryptoService;
        this.deviceQrCodeService = deviceQrCodeService;
        this.trackingAuditService = trackingAuditService;
        this.brokerProvisioningProperties = brokerProvisioningProperties;
        this.mqttBrokerUrl = mqttBrokerUrl;
    }

    public DeviceRegistryService(
            GpsDeviceRepository gpsDeviceRepository,
            GpsDeviceCredentialRepository gpsDeviceCredentialRepository,
            DeviceCredentialGenerator credentialGenerator,
            DeviceCredentialCryptoService credentialCryptoService,
            TrackingAuditPersistenceService trackingAuditService) {
        this(gpsDeviceRepository, gpsDeviceCredentialRepository, credentialGenerator,
                credentialCryptoService, new DeviceQrCodeService(), trackingAuditService,
                new BrokerProvisioningProperties(), "ssl://localhost:8883");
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
        device.setProvisioningStatus(brokerProvisioningProperties.isEnabled()
                ? DeviceProvisioningStatus.PROVISIONING
                : DeviceProvisioningStatus.READY);
        GpsDevice saved = gpsDeviceRepository.save(device);
        GpsDeviceCredential credential = gpsDeviceCredentialRepository.save(createCredential(saved, generated));
        auditDevice(saved, TrackingAuditAction.GPS_DEVICE_REGISTERED);
        return provisioningResponse(saved, credential, !brokerProvisioningProperties.isEnabled());
    }

    @Transactional(readOnly = true)
    public GpsDeviceDto getByDeviceCode(String deviceCode) {
        return GpsDeviceDto.from(findDevice(deviceCode));
    }

    @Transactional(readOnly = true)
    public Page<GpsDeviceDto> listDevices(
            String keyword,
            DeviceCredentialStatus credentialStatus,
            TrackerState trackerState,
            Pageable pageable) {
        Specification<GpsDevice> spec = (root, query, cb) -> cb.conjunction();

        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("deviceCode")), pattern),
                    cb.like(cb.lower(root.get("credentialRef")), pattern)));
        }

        if (credentialStatus != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("credentialStatus"), credentialStatus));
        }

        if (trackerState != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("trackerState"), trackerState));
        }

        return gpsDeviceRepository.findAll(spec, pageable).map(GpsDeviceDto::from);
    }

    @Transactional
    public DeviceProvisioningResponse rotateCredential(String deviceCode) {
        GpsDevice device = findDevice(deviceCode);
        Instant rotatedAt = Instant.now();
        gpsDeviceCredentialRepository.findByDeviceAndStatus(device, DeviceCredentialStatus.ACTIVE)
                .forEach(activeCredential -> {
                    activeCredential.setStatus(DeviceCredentialStatus.ROTATED);
                    activeCredential.setRotatedAt(rotatedAt);
                    activeCredential.setGraceExpiresAt(rotatedAt.plus(java.time.Duration.ofHours(24)));
                    gpsDeviceCredentialRepository.save(activeCredential);
                });
        gpsDeviceCredentialRepository.flush();

        DeviceCredentialGenerator.GeneratedDeviceCredential generated = credentialGenerator.generate();
        GpsDeviceCredential credential = gpsDeviceCredentialRepository.save(createCredential(device, generated));
        device.setCredentialRef(generated.credentialRef());
        device.setCredentialStatus(DeviceCredentialStatus.ACTIVE);
        device.setProvisioningStatus(brokerProvisioningProperties.isEnabled()
                ? DeviceProvisioningStatus.PROVISIONING
                : DeviceProvisioningStatus.READY);
        device.setBrokerSyncError(null);
        GpsDevice saved = gpsDeviceRepository.save(device);
        auditDevice(saved, TrackingAuditAction.GPS_DEVICE_CREDENTIAL_ROTATED);
        return provisioningResponse(saved, credential, !brokerProvisioningProperties.isEnabled());
    }

    @Transactional
    public DeviceProvisioningResponse revealProvisioningBundle(String deviceCode) {
        GpsDevice device = gpsDeviceRepository.findLockedByDeviceCode(deviceCode)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.DEVICE_NOT_FOUND,
                        "GPS device was not found",
                        HttpStatus.NOT_FOUND));
        if (device.getProvisioningStatus() != DeviceProvisioningStatus.READY) {
            throw new AppException(
                    TrackingErrorCodes.DEVICE_NOT_READY,
                    "GPS device provisioning is not ready",
                    HttpStatus.CONFLICT);
        }
        GpsDeviceCredential credential = activeCredential(device);
        if (credential.getBrokerSyncStatus() != BrokerSyncStatus.SYNCED
                && credential.getBrokerSyncStatus() != BrokerSyncStatus.NOT_REQUIRED) {
            throw new AppException(
                    TrackingErrorCodes.DEVICE_NOT_READY,
                    "GPS device broker credential is not synchronized",
                    HttpStatus.CONFLICT);
        }
        if (credential.getRevealedAt() != null) {
            throw new AppException(
                    TrackingErrorCodes.DEVICE_PROVISIONING_ALREADY_REVEALED,
                    "GPS provisioning bundle has already been revealed",
                    HttpStatus.GONE);
        }
        DeviceProvisioningResponse response = response(device, credential);
        credential.setRevealedAt(Instant.now());
        gpsDeviceCredentialRepository.save(credential);
        auditDevice(device, TrackingAuditAction.GPS_DEVICE_PROVISIONING_REVEALED);
        return response;
    }

    @Transactional
    public GpsDeviceDto retryBrokerSync(String deviceCode) {
        GpsDevice device = gpsDeviceRepository.findLockedByDeviceCode(deviceCode)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.DEVICE_NOT_FOUND,
                        "GPS device was not found",
                        HttpStatus.NOT_FOUND));
        if (!brokerProvisioningProperties.isEnabled()) {
            throw new AppException(
                    TrackingErrorCodes.BROKER_PROVISIONING_DISABLED,
                    "Broker provisioning is disabled",
                    HttpStatus.CONFLICT);
        }
        java.util.List<GpsDeviceCredential> credentials = device.getProvisioningStatus() == DeviceProvisioningStatus.REVOKED
                ? gpsDeviceCredentialRepository.findByDeviceAndStatus(device, DeviceCredentialStatus.REVOKED)
                : java.util.List.of(activeCredential(device));
        if (credentials.isEmpty()) {
            throw new AppException(TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                    "GPS credential was not found for broker retry", HttpStatus.CONFLICT);
        }
        credentials.forEach(credential -> {
            credential.setBrokerSyncStatus(BrokerSyncStatus.PENDING);
            credential.setBrokerSyncAttempts(0);
            credential.setBrokerSyncNextAttemptAt(Instant.now());
        });
        if (device.getProvisioningStatus() != DeviceProvisioningStatus.REVOKED) {
            device.setProvisioningStatus(DeviceProvisioningStatus.PROVISIONING);
        }
        device.setBrokerSyncError(null);
        gpsDeviceCredentialRepository.saveAll(credentials);
        gpsDeviceRepository.save(device);
        auditDevice(device, TrackingAuditAction.GPS_DEVICE_BROKER_SYNC_RETRIED);
        return GpsDeviceDto.from(device);
    }

    @Transactional
    public GpsDeviceDto revoke(String deviceCode) {
        GpsDevice device = gpsDeviceRepository.findLockedByDeviceCode(deviceCode)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.DEVICE_NOT_FOUND,
                        "GPS device was not found",
                        HttpStatus.NOT_FOUND));
        Instant now = Instant.now();
        gpsDeviceCredentialRepository.findByDeviceAndStatusIn(device,
                        java.util.List.of(DeviceCredentialStatus.ACTIVE, DeviceCredentialStatus.ROTATED))
                .forEach(credential -> {
                    credential.setStatus(DeviceCredentialStatus.REVOKED);
                    credential.setRevokedAt(now);
                    credential.setGraceExpiresAt(now);
                    credential.setBrokerSyncStatus(brokerProvisioningProperties.isEnabled()
                            ? BrokerSyncStatus.PENDING
                            : BrokerSyncStatus.NOT_REQUIRED);
                    credential.setBrokerSyncNextAttemptAt(
                            brokerProvisioningProperties.isEnabled() ? now : null);
                });
        device.setCredentialStatus(DeviceCredentialStatus.REVOKED);
        device.setProvisioningStatus(DeviceProvisioningStatus.REVOKED);
        device.setBrokerSyncError(null);
        gpsDeviceCredentialRepository.flush();
        gpsDeviceRepository.save(device);
        auditDevice(device, TrackingAuditAction.GPS_DEVICE_REVOKED);
        return GpsDeviceDto.from(device);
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
        credential.setProtocolVersion(2);
        credential.setMqttClientId("gps-" + device.getDeviceCode());
        credential.setMqttUsername(device.getDeviceCode());
        String mqttPassword = credentialGenerator.generateSecret();
        credential.setEncryptedMqttPassword(credentialCryptoService.encrypt(mqttPassword));
        credential.setMqttPasswordHash(credentialGenerator.hash(mqttPassword));
        credential.setBrokerSyncStatus(brokerProvisioningProperties.isEnabled()
                ? BrokerSyncStatus.PENDING
                : BrokerSyncStatus.NOT_REQUIRED);
        credential.setBrokerSyncNextAttemptAt(
                brokerProvisioningProperties.isEnabled() ? Instant.now() : null);
        return credential;
    }

    private DeviceProvisioningResponse provisioningResponse(
            GpsDevice device,
            GpsDeviceCredential credential,
            boolean revealImmediately) {
        if (!revealImmediately) {
            return new DeviceProvisioningResponse(GpsDeviceDto.from(device), null);
        }
        DeviceProvisioningResponse response = response(device, credential);
        credential.setRevealedAt(Instant.now());
        gpsDeviceCredentialRepository.save(credential);
        return response;
    }

    private DeviceProvisioningResponse response(GpsDevice device, GpsDeviceCredential stored) {
        String qrPayload = deviceQrCodeService.payloadFor(device.getDeviceCode());
        String mqttPassword = credentialCryptoService.decrypt(stored.getEncryptedMqttPassword());
        return new DeviceProvisioningResponse(
                GpsDeviceDto.from(device),
                new DeviceCredentialProvisioningDto(
                        2,
                        stored.getCredentialRef(),
                        credentialCryptoService.decrypt(stored.getEncryptedSecret()),
                        mqttBrokerUrl,
                        stored.getMqttClientId(),
                        stored.getMqttUsername(),
                        mqttPassword,
                        MQTT_TOPIC_PREFIX + device.getDeviceCode() + MQTT_TOPIC_SUFFIX,
                        "/api/v1/tracking/telemetry",
                        qrPayload,
                        deviceQrCodeService.pngDataUriFor(qrPayload)));
    }

    private GpsDeviceCredential activeCredential(GpsDevice device) {
        return gpsDeviceCredentialRepository.findByDeviceAndStatus(device, DeviceCredentialStatus.ACTIVE)
                .stream()
                .findFirst()
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.INVALID_DEVICE_CREDENTIAL,
                        "Active GPS credential was not found",
                        HttpStatus.CONFLICT));
    }

    private void auditDevice(GpsDevice device, TrackingAuditAction action) {
        trackingAuditService.record(null, null, null, null, device.getId(), null,
                action, null, "ALLOWED", null);
    }
}

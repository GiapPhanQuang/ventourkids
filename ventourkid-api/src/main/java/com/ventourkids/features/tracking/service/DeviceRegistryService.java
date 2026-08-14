package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.config.BrokerProvisioningProperties;
import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.GpsDeviceCredential;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceRegistryService {

    private final GpsDeviceRepository gpsDeviceRepository;
    private final GpsDeviceCredentialRepository gpsDeviceCredentialRepository;
    private final DeviceCredentialCryptoService cryptoService;
    private final MosquittoDynamicSecurityClient mosquittoClient;
    private final BrokerProvisioningTransactionService brokerProvisioningTransactionService;
    private final BrokerProvisioningProperties brokerProvisioningProperties;
    private final DeviceQrCodeService deviceQrCodeService;
    private final ObjectMapper objectMapper;

    @Transactional
    public DeviceProvisioningResult registerDevice(RegisterDeviceRequest request) {
        String deviceCode = request.getDeviceCode();
        if (gpsDeviceRepository.existsByDeviceCode(deviceCode)) {
            throw new AppException("GPS_DEVICE_EXISTS",
                    "Mã thiết bị đã tồn tại: " + deviceCode, HttpStatus.CONFLICT);
        }

        String credentialRef = "CR-" + UUID.randomUUID().toString().substring(0, 8);
        boolean brokerEnabled = mosquittoClient.isEnabled();
        GpsDevice device = GpsDevice.builder()
                .deviceCode(deviceCode)
                .credentialRef(credentialRef)
                .credentialStatus("ACTIVE")
                .signalStatus("UNKNOWN")
                .deviceStatus("AVAILABLE")
                .provisioningStatus(brokerEnabled ? "PROVISIONING" : "READY")
                .build();
        device = gpsDeviceRepository.save(device);

        GpsDeviceCredential credential = issueCredential(device, credentialRef,
                request.getProtocolVersion() != null ? request.getProtocolVersion() : 1, brokerEnabled);

        return toProvisioningResult(device, credential, brokerEnabled);
    }

    @Transactional
    public DeviceProvisioningResult rotateCredential(String deviceCode) {
        GpsDevice device = getDeviceByCode(deviceCode);
        gpsDeviceCredentialRepository.findByDeviceIdAndStatus(device.getId(), "ACTIVE")
                .forEach(existing -> {
                    existing.setStatus("ROTATED");
                    existing.setRotatedAt(Instant.now());
                    // Stable MQTT identity (client_<code> / device_<code>) is reused on the new ACTIVE row.
                    // uq_gps_credential_mqtt_client_id / uq_gps_credential_mqtt_username are unique for any
                    // non-null value across all statuses, so release them from the rotated row first.
                    existing.setMqttClientId(null);
                    existing.setMqttUsername(null);
                    // saveAndFlush: the old row must hit the DB before the new ACTIVE row is inserted below,
                    // otherwise Hibernate's default insert-before-update flush order trips the
                    // uq_gps_device_credentials_active_device (and mqtt identity) unique indexes.
                    gpsDeviceCredentialRepository.saveAndFlush(existing);
                });

        String credentialRef = "CR-" + UUID.randomUUID().toString().substring(0, 8);
        boolean brokerEnabled = mosquittoClient.isEnabled();
        device.setCredentialRef(credentialRef);
        device.setCredentialStatus("ACTIVE");
        device.setProvisioningStatus(brokerEnabled ? "PROVISIONING" : "READY");
        device = gpsDeviceRepository.save(device);

        GpsDeviceCredential credential = issueCredential(device, credentialRef, 1, brokerEnabled);

        return toProvisioningResult(device, credential, brokerEnabled);
    }

    @Transactional
    public DeviceProvisioningResult revealProvisioningBundle(String deviceCode) {
        GpsDevice device = getDeviceByCode(deviceCode);
        if ("REVOKED".equalsIgnoreCase(device.getProvisioningStatus())) {
            throw new AppException("GPS_DEVICE_REVOKED",
                    "Thiết bị đã bị thu hồi, không thể lấy bundle cấu hình", HttpStatus.CONFLICT);
        }
        if (!"READY".equalsIgnoreCase(device.getProvisioningStatus())) {
            throw new AppException("GPS_DEVICE_NOT_READY",
                    "Thiết bị chưa sẵn sàng cấp bundle cấu hình", HttpStatus.CONFLICT);
        }
        boolean brokerEnabled = mosquittoClient.isEnabled();
        GpsDeviceCredential credential = gpsDeviceCredentialRepository
                .findByDeviceIdAndStatus(device.getId(), "ACTIVE")
                .stream()
                .findFirst()
                .orElseGet(() -> issueMissingCredential(device, brokerEnabled));
        credential.setRevealedAt(Instant.now());
        credential = gpsDeviceCredentialRepository.save(credential);

        return DeviceProvisioningResult.builder()
                .device(device)
                .provisioning(toBundle(device, credential))
                .build();
    }

    private GpsDeviceCredential issueMissingCredential(GpsDevice device, boolean brokerEnabled) {
        String credentialRef = StringUtils.hasText(device.getCredentialRef())
                ? device.getCredentialRef()
                : "CR-" + UUID.randomUUID().toString().substring(0, 8);
        if (gpsDeviceCredentialRepository.findByCredentialRef(credentialRef).isPresent()) {
            credentialRef = "CR-" + UUID.randomUUID().toString().substring(0, 8);
        }
        device.setCredentialRef(credentialRef);
        device.setCredentialStatus("ACTIVE");
        GpsDevice saved = gpsDeviceRepository.save(device);
        log.warn("Issued missing ACTIVE credential for device {}", saved.getDeviceCode());
        return issueCredential(saved, credentialRef, 1, brokerEnabled);
    }

    private GpsDeviceCredential issueCredential(GpsDevice device, String credentialRef, Integer protocolVersion,
            boolean brokerEnabled) {
        String rawSecret = cryptoService.generateSecret();
        String encryptedSecret = cryptoService.encryptSecret(rawSecret);
        String secretHash = cryptoService.hashSecret(rawSecret);
        String mqttUsername = "device_" + device.getDeviceCode().toLowerCase();
        String mqttPassword = cryptoService.generateSecret();

        GpsDeviceCredential credential = GpsDeviceCredential.builder()
                .deviceId(device.getId())
                .credentialRef(credentialRef)
                .encryptedSecret(encryptedSecret)
                .secretHash(secretHash)
                .status("ACTIVE")
                .protocolVersion(protocolVersion)
                .keyVersion("v1")
                .mqttClientId("client_" + device.getDeviceCode().toLowerCase())
                .mqttUsername(mqttUsername)
                .encryptedMqttPassword(cryptoService.encryptSecret(mqttPassword))
                .mqttPasswordHash(cryptoService.hashSecret(mqttPassword))
                .brokerSyncStatus(brokerEnabled ? "PENDING" : "NOT_REQUIRED")
                .brokerSyncAttempts(0)
                .brokerSyncNextAttemptAt(Instant.now())
                .build();
        credential = gpsDeviceCredentialRepository.save(credential);

        if (brokerEnabled) {
            try {
                brokerProvisioningTransactionService.synchronize(credential.getId());
            } catch (RuntimeException exception) {
                log.warn("Immediate broker provisioning failed for {}: {}", device.getDeviceCode(), exception.getMessage());
            }
        }
        return credential;
    }

    /** Bundle chỉ trả ngay khi không cần chờ broker đồng bộ — nếu không, phải reveal riêng sau khi READY. */
    private DeviceProvisioningResult toProvisioningResult(GpsDevice device, GpsDeviceCredential credential,
            boolean brokerEnabled) {
        ProvisioningBundleResponse bundle = brokerEnabled ? null : toBundle(device, credential);
        return DeviceProvisioningResult.builder()
                .device(device)
                .provisioning(bundle)
                .build();
    }

    private ProvisioningBundleResponse toBundle(GpsDevice device, GpsDeviceCredential credential) {
        String rawSecret = cryptoService.decryptSecret(credential.getEncryptedSecret());
        String mqttPassword = cryptoService.decryptSecret(credential.getEncryptedMqttPassword());
        String topic = "ventourkids/v1/devices/" + credential.getMqttUsername() + "/telemetry";
        String qrPayload = device.getDeviceCode() + ":" + credential.getCredentialRef();
        String mqttBrokerUrl = brokerProvisioningProperties.getPublicBrokerUrl();
        String emulatorQrPayload = toEmulatorQrPayload(device, credential, rawSecret, mqttPassword, topic, mqttBrokerUrl);
        return ProvisioningBundleResponse.builder()
                .deviceCode(device.getDeviceCode())
                .credentialRef(credential.getCredentialRef())
                .secret(rawSecret)
                .mqttBrokerUrl(mqttBrokerUrl)
                .mqttClientId(credential.getMqttClientId())
                .mqttUsername(credential.getMqttUsername())
                .mqttPassword(mqttPassword)
                .mqttTopic(topic)
                .httpsEndpoint("/api/v1/tracking/device-telemetry")
                .qrPayload(qrPayload)
                .qrCodeDataUri(deviceQrCodeService.generateQrDataUri(qrPayload))
                .emulatorQrPayload(emulatorQrPayload)
                .emulatorQrCodeDataUri(deviceQrCodeService.generateQrDataUri(emulatorQrPayload))
                .build();
    }

    private String toEmulatorQrPayload(GpsDevice device, GpsDeviceCredential credential, String rawSecret,
            String mqttPassword, String topic, String mqttBrokerUrl) {
        try {
            String json = objectMapper.writeValueAsString(Map.of(
                    "v", 1,
                    "deviceCode", device.getDeviceCode(),
                    "mqttBrokerUrl", mqttBrokerUrl == null ? "" : mqttBrokerUrl,
                    "mqttClientId", credential.getMqttClientId(),
                    "mqttUsername", credential.getMqttUsername(),
                    "mqttPassword", mqttPassword,
                    "mqttTopic", topic,
                    "credentialRef", credential.getCredentialRef(),
                    "secretKey", rawSecret));
            return "ventourkids:gpsemulator-config:v1:"
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot create GPS emulator QR payload", exception);
        }
    }

    @Transactional
    public GpsDevice retryBrokerSync(String deviceCode) {
        GpsDevice device = getDeviceByCode(deviceCode);
        GpsDeviceCredential credential = gpsDeviceCredentialRepository.findByDeviceIdAndStatus(device.getId(), "ACTIVE")
                .stream()
                .findFirst()
                .orElseThrow(() -> new AppException("GPS_CREDENTIAL_NOT_FOUND",
                        "Thiết bị chưa có credential đang hiệu lực", HttpStatus.CONFLICT));
        credential.setBrokerSyncStatus("PENDING");
        credential.setBrokerSyncNextAttemptAt(Instant.now());
        gpsDeviceCredentialRepository.save(credential);
        device.setProvisioningStatus("PROVISIONING");
        device = gpsDeviceRepository.save(device);
        if (mosquittoClient.isEnabled()) {
            brokerProvisioningTransactionService.synchronize(credential.getId());
        }
        return device;
    }

    @Transactional
    public GpsDevice revokeDevice(String deviceCode) {
        GpsDevice device = getDeviceByCode(deviceCode);
        device.setProvisioningStatus("REVOKED");
        device.setCredentialStatus("REVOKED");
        device = gpsDeviceRepository.save(device);
        List<GpsDeviceCredential> credentials = gpsDeviceCredentialRepository.findByDeviceId(device.getId());
        for (GpsDeviceCredential credential : credentials) {
            credential.setStatus("REVOKED");
            credential.setRevokedAt(Instant.now());
            if (mosquittoClient.isEnabled() && credential.getMqttUsername() != null) {
                credential.setBrokerSyncStatus("PENDING");
                credential.setBrokerSyncNextAttemptAt(Instant.now());
            } else {
                credential.setBrokerSyncStatus("NOT_REQUIRED");
            }
            gpsDeviceCredentialRepository.save(credential);
            if (mosquittoClient.isEnabled()) {
                brokerProvisioningTransactionService.synchronize(credential.getId());
            }
        }
        return device;
    }

    public Page<GpsDevice> search(String keyword, String credentialStatus, String deviceStatus, Pageable pageable) {
        return gpsDeviceRepository.search(keyword, credentialStatus, deviceStatus, pageable);
    }

    public GpsDevice getDeviceByCode(String deviceCode) {
        if (!StringUtils.hasText(deviceCode)) {
            throw new AppException("GPS_DEVICE_NOT_FOUND", "Chưa chọn mã thiết bị", HttpStatus.BAD_REQUEST);
        }
        String code = deviceCode.trim();
        return gpsDeviceRepository.findByDeviceCode(code)
                .or(() -> gpsDeviceRepository.findByDeviceCodeIgnoreCase(code))
                .orElseThrow(() -> new AppException("GPS_DEVICE_NOT_FOUND",
                        "Không tìm thấy thiết bị: " + code, HttpStatus.NOT_FOUND));
    }
}

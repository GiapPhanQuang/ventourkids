package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.GpsDevice;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

public class DeviceDto {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RegisterDeviceRequest {
        private String deviceCode;
        private Integer protocolVersion;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DeviceCredentialResponse {
        private UUID deviceId;
        private String deviceCode;
        private String credentialRef;
        private String secretKey;
        private String mqttUsername;
        private String mqttPassword;
        private Integer protocolVersion;
        private String status;
    }

    /** Bundle "reveal-once" — chỉ trả raw secret khi đăng ký/xoay credential/reveal, không bao giờ lưu lại raw. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ProvisioningBundleResponse {
        private String deviceCode;
        private String credentialRef;
        private String secret;
        private String mqttBrokerUrl;
        private String mqttClientId;
        private String mqttUsername;
        private String mqttPassword;
        private String mqttTopic;
        private String httpsEndpoint;
        private String qrPayload;
        private String qrCodeDataUri;
        /** QR provisioning riêng cho GPS emulator; chứa bundle credential reveal-once. */
        private String emulatorQrPayload;
        private String emulatorQrCodeDataUri;
    }

    /** Kết quả cho register/rotate/reveal — device luôn có, provisioning null khi broker chưa đồng bộ xong. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DeviceProvisioningResult {
        private GpsDevice device;
        private ProvisioningBundleResponse provisioning;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AssignTrackerRequest {
        private UUID deviceId;
        /** Optional — resolved when deviceId is null. */
        private String deviceCode;
        private UUID operationPlanId;
        private String targetType; // VEHICLE, SELECTED_STUDENT, GROUP
        private UUID operationVehicleId;
        private UUID rosterStudentId;
        private UUID targetId;
        private String selectedTrackerReason;
        private Boolean schoolConfirmedAuthorization;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReplaceTrackerRequest {
        private UUID currentAssignmentId;
        private UUID newDeviceId;
        private String replacementReason;
        private String qrCodeToken;
        /** Mobile contract aliases */
        private String newDeviceQrPayload;
        private String reason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TrackerAssignmentResponse {
        private UUID assignmentId;
        private UUID deviceId;
        private String deviceCode;
        private UUID operationPlanId;
        private String targetType;
        private UUID operationVehicleId;
        private UUID rosterStudentId;
        private boolean active;
        private boolean replaced;
        private String lastLocationJson;
        private Instant assignedAt;
    }
}

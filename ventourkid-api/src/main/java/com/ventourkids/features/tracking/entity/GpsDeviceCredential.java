package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gps_device_credentials")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GpsDeviceCredential {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "credential_ref", nullable = false, length = 160)
    private String credentialRef;

    @Column(name = "encrypted_secret", nullable = false, columnDefinition = "TEXT")
    private String encryptedSecret;

    @Column(name = "secret_hash", nullable = false, length = 96)
    private String secretHash;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "ACTIVE";

    @Column(name = "protocol_version", nullable = false)
    @Builder.Default
    private Integer protocolVersion = 1;

    @Column(name = "key_version", nullable = false, length = 40)
    @Builder.Default
    private String keyVersion = "v1";

    @Column(name = "mqtt_client_id", length = 160)
    private String mqttClientId;

    @Column(name = "mqtt_username", length = 160)
    private String mqttUsername;

    @Column(name = "encrypted_mqtt_password", columnDefinition = "TEXT")
    private String encryptedMqttPassword;

    @Column(name = "mqtt_password_hash", length = 96)
    private String mqttPasswordHash;

    @Column(name = "broker_sync_status", nullable = false, length = 30)
    @Builder.Default
    private String brokerSyncStatus = "NOT_REQUIRED";

    @Column(name = "broker_sync_attempts", nullable = false)
    @Builder.Default
    private Integer brokerSyncAttempts = 0;

    @Column(name = "broker_sync_next_attempt_at")
    private Instant brokerSyncNextAttemptAt;

    @Column(name = "broker_synced_at")
    private Instant brokerSyncedAt;

    @Column(name = "grace_expires_at")
    private Instant graceExpiresAt;

    @Column(name = "revealed_at")
    private Instant revealedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "rotated_at")
    private Instant rotatedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}

package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gps_devices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GpsDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "device_code", nullable = false, length = 80)
    private String deviceCode;

    @Column(name = "credential_ref", nullable = false, length = 160)
    private String credentialRef;

    @Column(name = "credential_status", nullable = false, length = 20)
    @Builder.Default
    private String credentialStatus = "ACTIVE";

    @Column(name = "signal_status", nullable = false, length = 20)
    @Builder.Default
    private String signalStatus = "UNKNOWN";

    @Column(name = "device_status", nullable = false, length = 20)
    @Builder.Default
    private String deviceStatus = "AVAILABLE";

    @Column(name = "provisioning_status", nullable = false, length = 30)
    @Builder.Default
    private String provisioningStatus = "READY";

    @Column(name = "broker_sync_error", length = 1000)
    private String brokerSyncError;

    @Column(name = "last_authenticated_at")
    private Instant lastAuthenticatedAt;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "last_message_received_at")
    private Instant lastMessageReceivedAt;

    @Column(name = "last_position_recorded_at")
    private Instant lastPositionRecordedAt;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @Column(name = "battery_level")
    private Integer batteryLevel;

    @Column(name = "signal_quality")
    private Integer signalQuality;

    @Column(name = "ingestion_boot_id")
    private UUID ingestionBootId;

    @Column(name = "ingestion_highest_sequence_no")
    private Long ingestionHighestSequenceNo;

    @Column(name = "ingestion_highest_recorded_at")
    private Instant ingestionHighestRecordedAt;

    @Column(name = "ingestion_last_received_at")
    private Instant ingestionLastReceivedAt;

    @Column(name = "ingestion_firmware_version", length = 80)
    private String ingestionFirmwareVersion;

    @Column(name = "ingestion_sequence_gap_count")
    @Builder.Default
    private Long ingestionSequenceGapCount = 0L;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (updatedAt == null) updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}

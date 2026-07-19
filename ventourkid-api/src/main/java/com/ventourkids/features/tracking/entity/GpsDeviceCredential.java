package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gps_device_credentials")
public class GpsDeviceCredential {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private GpsDevice device;

    @Column(nullable = false, unique = true, length = 160)
    private String credentialRef;

    @Column(nullable = false, columnDefinition = "text")
    private String encryptedSecret;

    @Column(nullable = false, length = 96)
    private String secretHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeviceCredentialStatus status = DeviceCredentialStatus.ACTIVE;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant rotatedAt;
    private Instant revokedAt;
    private Instant graceExpiresAt;
    private Instant revealedAt;
    private Integer protocolVersion = 1;

    @Column(nullable = false, length = 40)
    private String keyVersion = "v1";

    @Column(length = 160)
    private String mqttClientId;

    @Column(length = 160)
    private String mqttUsername;

    @Column(columnDefinition = "text")
    private String encryptedMqttPassword;

    @Column(length = 96)
    private String mqttPasswordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BrokerSyncStatus brokerSyncStatus = BrokerSyncStatus.NOT_REQUIRED;
    private int brokerSyncAttempts;
    private Instant brokerSyncNextAttemptAt;
    private Instant brokerSyncedAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (brokerSyncStatus == BrokerSyncStatus.PENDING && brokerSyncNextAttemptAt == null) {
            brokerSyncNextAttemptAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public GpsDevice getDevice() {
        return device;
    }

    public void setDevice(GpsDevice device) {
        this.device = device;
    }

    public String getCredentialRef() {
        return credentialRef;
    }

    public void setCredentialRef(String credentialRef) {
        this.credentialRef = credentialRef;
    }

    public String getEncryptedSecret() {
        return encryptedSecret;
    }

    public void setEncryptedSecret(String encryptedSecret) {
        this.encryptedSecret = encryptedSecret;
    }

    public String getSecretHash() {
        return secretHash;
    }

    public void setSecretHash(String secretHash) {
        this.secretHash = secretHash;
    }

    public DeviceCredentialStatus getStatus() {
        return status;
    }

    public void setStatus(DeviceCredentialStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getRotatedAt() {
        return rotatedAt;
    }

    public void setRotatedAt(Instant rotatedAt) {
        this.rotatedAt = rotatedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }

    public Instant getGraceExpiresAt() {
        return graceExpiresAt;
    }

    public void setGraceExpiresAt(Instant graceExpiresAt) {
        this.graceExpiresAt = graceExpiresAt;
    }

    public Instant getRevealedAt() {
        return revealedAt;
    }

    public void setRevealedAt(Instant revealedAt) {
        this.revealedAt = revealedAt;
    }

    public Integer getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(Integer protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    public String getKeyVersion() {
        return keyVersion;
    }

    public void setKeyVersion(String keyVersion) {
        this.keyVersion = keyVersion;
    }

    public String getMqttClientId() {
        return mqttClientId;
    }

    public void setMqttClientId(String mqttClientId) {
        this.mqttClientId = mqttClientId;
    }

    public String getMqttUsername() {
        return mqttUsername;
    }

    public void setMqttUsername(String mqttUsername) {
        this.mqttUsername = mqttUsername;
    }

    public String getEncryptedMqttPassword() {
        return encryptedMqttPassword;
    }

    public void setEncryptedMqttPassword(String encryptedMqttPassword) {
        this.encryptedMqttPassword = encryptedMqttPassword;
    }

    public String getMqttPasswordHash() {
        return mqttPasswordHash;
    }

    public void setMqttPasswordHash(String mqttPasswordHash) {
        this.mqttPasswordHash = mqttPasswordHash;
    }

    public BrokerSyncStatus getBrokerSyncStatus() {
        return brokerSyncStatus;
    }

    public void setBrokerSyncStatus(BrokerSyncStatus brokerSyncStatus) {
        this.brokerSyncStatus = brokerSyncStatus;
    }

    public int getBrokerSyncAttempts() { return brokerSyncAttempts; }
    public void setBrokerSyncAttempts(int value) { brokerSyncAttempts = value; }
    public Instant getBrokerSyncNextAttemptAt() { return brokerSyncNextAttemptAt; }
    public void setBrokerSyncNextAttemptAt(Instant value) { brokerSyncNextAttemptAt = value; }
    public Instant getBrokerSyncedAt() { return brokerSyncedAt; }
    public void setBrokerSyncedAt(Instant value) { brokerSyncedAt = value; }
}

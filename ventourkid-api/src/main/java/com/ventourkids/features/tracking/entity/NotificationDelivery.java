package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_deliveries")
public class NotificationDelivery {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID trackingAlertId;
    private UUID recipientAccountId;
    private String channel;
    private String status = "PENDING";
    private int attemptCount;
    private String providerMessageId;
    private String lastError;
    private Instant nextAttemptAt;
    private Instant sentAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = updatedAt = now;
        nextAttemptAt = nextAttemptAt == null ? now : nextAttemptAt;
    }

    @PreUpdate
    void preUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getTrackingAlertId() { return trackingAlertId; }
    public void setTrackingAlertId(UUID value) { trackingAlertId = value; }
    public UUID getRecipientAccountId() { return recipientAccountId; }
    public void setRecipientAccountId(UUID value) { recipientAccountId = value; }
    public String getChannel() { return channel; }
    public void setChannel(String value) { channel = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public int getAttemptCount() { return attemptCount; }
    public void setAttemptCount(int value) { attemptCount = value; }
    public String getProviderMessageId() { return providerMessageId; }
    public void setProviderMessageId(String value) { providerMessageId = value; }
    public String getLastError() { return lastError; }
    public void setLastError(String value) { lastError = value; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public void setNextAttemptAt(Instant value) { nextAttemptAt = value; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant value) { sentAt = value; }
}

package com.ventourkids.features.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationCategory category;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "reference_type", length = 40)
    private String referenceType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> payload = new HashMap<>();

    @Column(name = "source_event", length = 80)
    private String sourceEvent;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (payload == null) {
            payload = new HashMap<>();
        }
    }

    public static Notification create(NotificationType type,
                                    NotificationPriority priority,
                                    NotificationCategory category,
                                    String title,
                                    String body,
                                    UUID referenceId,
                                    String referenceType,
                                    Map<String, Object> payload,
                                    String sourceEvent) {
        Notification notification = new Notification();
        notification.type = type;
        notification.priority = priority;
        notification.category = category;
        notification.title = title;
        notification.body = body;
        notification.referenceId = referenceId;
        notification.referenceType = referenceType;
        notification.payload = payload != null ? new HashMap<>(payload) : new HashMap<>();
        notification.sourceEvent = sourceEvent;
        return notification;
    }

    public UUID getId() {
        return id;
    }

    public NotificationType getType() {
        return type;
    }

    public NotificationPriority getPriority() {
        return priority;
    }

    public NotificationCategory getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public String getSourceEvent() {
        return sourceEvent;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

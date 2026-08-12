package com.ventourkids.management.activity.entity;

import com.ventourkids.management.destination.entity.Destination;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "activity_templates")
public class Activity {
    @Id
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String detail;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "name_i18n", columnDefinition = "jsonb")
    private Map<String, String> nameI18n = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "description_i18n", columnDefinition = "jsonb")
    private Map<String, String> descriptionI18n = new HashMap<>();

    /** Phân loại: NORMAL (danh mục) hoặc PICKUP/DROPOFF (activity hệ thống đón/trả tại trường). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @org.hibernate.annotations.ColumnDefault("'NORMAL'")
    private ActivityKind kind = ActivityKind.NORMAL;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_id", nullable = false)
    private Destination destination;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ActivityStatus status = ActivityStatus.ACTIVE;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public Map<String, String> getNameI18n() {
        return nameI18n != null ? nameI18n : new HashMap<>();
    }

    public void setNameI18n(Map<String, String> nameI18n) {
        this.nameI18n = nameI18n != null ? nameI18n : new HashMap<>();
    }

    public Map<String, String> getDescriptionI18n() {
        return descriptionI18n != null ? descriptionI18n : new HashMap<>();
    }

    public void setDescriptionI18n(Map<String, String> descriptionI18n) {
        this.descriptionI18n = descriptionI18n != null ? descriptionI18n : new HashMap<>();
    }

    public String getLocalizedName(String languageCode) {
        if (languageCode != null && nameI18n != null && nameI18n.containsKey(languageCode.toLowerCase())) {
            String val = nameI18n.get(languageCode.toLowerCase());
            if (val != null && !val.isBlank()) return val;
        }
        return nameI18n != null ? nameI18n.getOrDefault("vi", name) : name;
    }

    public String getLocalizedDetail(String languageCode) {
        if (languageCode != null && descriptionI18n != null && descriptionI18n.containsKey(languageCode.toLowerCase())) {
            String val = descriptionI18n.get(languageCode.toLowerCase());
            if (val != null) return val;
        }
        return descriptionI18n != null ? descriptionI18n.getOrDefault("vi", detail) : detail;
    }

    public ActivityKind getKind() {
        return kind;
    }

    public void setKind(ActivityKind kind) {
        this.kind = kind;
    }

    public Destination getDestination() {
        return destination;
    }

    public void setDestination(Destination destination) {
        this.destination = destination;
    }

    public ActivityStatus getStatus() {
        return status;
    }

    public void setStatus(ActivityStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

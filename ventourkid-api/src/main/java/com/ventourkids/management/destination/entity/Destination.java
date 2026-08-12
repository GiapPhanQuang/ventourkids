package com.ventourkids.management.destination.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.ventourkids.common.util.AutoTranslationUtil;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Destination partner catalog entry (ADR-06, KTBMS-DESTINATION-EDS-001 §5.3).
 *
 * <p>Fields mirror the ERD box {@code destinations} plus the two-state
 * {@code status} confirmed by the UI prototype. No {@code capacity} or
 * {@code safetyRules} fields — see ADR-06 §Context (known gap, intentionally
 * excluded).</p>
 */
@Entity
@Table(name = "destinations")
public class Destination {
    @Id
    private UUID id;

    @Column(name = "destination_name", nullable = false, length = 200)
    private String name;

    @Column(name = "contact_full_name", length = 200)
    private String contactFullName;

    @Column(length = 20)
    private String phone;

    @Column(length = 254)
    private String email;

    @Column(length = 500)
    private String address;

    // Reference price only — never added to booking/tour package pricing
    // automatically (EDS-001 §5.2 Confidence: Trung bình).
    @Column(name = "last_updated_price", precision = 14, scale = 2)
    private BigDecimal lastUpdatedPrice;

    private Double latitude;

    // ERD misspells this column as "longtitude" — normalized here (ADR-06 §Context).
    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DestinationStatus status = DestinationStatus.ACTIVE;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "name_i18n", columnDefinition = "jsonb")
    private Map<String, String> nameI18n = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "address_i18n", columnDefinition = "jsonb")
    private Map<String, String> addressI18n = new HashMap<>();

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
        nameI18n = AutoTranslationUtil.ensure3Languages(name, nameI18n);
        addressI18n = AutoTranslationUtil.ensure3Languages(address, addressI18n);
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        nameI18n = AutoTranslationUtil.ensure3Languages(name, nameI18n);
        addressI18n = AutoTranslationUtil.ensure3Languages(address, addressI18n);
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

    public String getContactFullName() {
        return contactFullName;
    }

    public void setContactFullName(String contactFullName) {
        this.contactFullName = contactFullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public BigDecimal getLastUpdatedPrice() {
        return lastUpdatedPrice;
    }

    public void setLastUpdatedPrice(BigDecimal lastUpdatedPrice) {
        this.lastUpdatedPrice = lastUpdatedPrice;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public DestinationStatus getStatus() {
        return status;
    }

    public void setStatus(DestinationStatus status) {
        this.status = status;
    }

    public Map<String, String> getNameI18n() {
        return nameI18n != null ? nameI18n : new HashMap<>();
    }

    public void setNameI18n(Map<String, String> nameI18n) {
        this.nameI18n = nameI18n != null ? nameI18n : new HashMap<>();
    }

    public Map<String, String> getAddressI18n() {
        return addressI18n != null ? addressI18n : new HashMap<>();
    }

    public void setAddressI18n(Map<String, String> addressI18n) {
        this.addressI18n = addressI18n != null ? addressI18n : new HashMap<>();
    }

    public String getLocalizedName(String languageCode) {
        if (languageCode != null && nameI18n != null && nameI18n.containsKey(languageCode.toLowerCase())) {
            String val = nameI18n.get(languageCode.toLowerCase());
            if (val != null && !val.isBlank()) return val;
        }
        return nameI18n != null ? nameI18n.getOrDefault("vi", name) : name;
    }

    public String getLocalizedAddress(String languageCode) {
        if (languageCode != null && addressI18n != null && addressI18n.containsKey(languageCode.toLowerCase())) {
            String val = addressI18n.get(languageCode.toLowerCase());
            if (val != null) return val;
        }
        return addressI18n != null ? addressI18n.getOrDefault("vi", address) : address;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

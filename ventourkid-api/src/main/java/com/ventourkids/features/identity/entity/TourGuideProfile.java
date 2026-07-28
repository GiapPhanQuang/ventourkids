package com.ventourkids.features.identity.entity;

import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tour-guide profile row on unified {@code user_profiles} (role_type=TOUR_GUIDE).
 * Registry fields (guideCode/licenseUrl/status) per ADR-RESOURCE-01.
 */
@Entity
@Table(name = "user_profiles")
@SQLRestriction("role_type = 'TOUR_GUIDE'")
public class TourGuideProfile {
    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(name = "role_type", nullable = false, length = 40)
    private String roleType = UserProfile.ROLE_TOUR_GUIDE;

    /** TG-0001 — sinh từ sequence tour_guide_code_seq khi có; bất biến sau tạo. */
    @Column(name = "guide_code", length = 20)
    private String guideCode;

    @Column(name = "license_url", length = 500)
    private String licenseUrl;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private TourGuideStatus status = TourGuideStatus.ACTIVE;

    /**
     * Free-form reference info beyond guideCode/licenseUrl (dateOfBirth, idNumber, languages, note...)
     * — same {@code user_profiles.attrs} jsonb column shared with other role types (see
     * {@link UserProfile#getAttrs()}), just not previously exposed on this entity view (2026-07-24).
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> attrs = new HashMap<>();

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
        roleType = UserProfile.ROLE_TOUR_GUIDE;
        if (status == null) {
            status = TourGuideStatus.ACTIVE;
        }
        if (attrs == null) {
            attrs = new HashMap<>();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        roleType = UserProfile.ROLE_TOUR_GUIDE;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Account getAccount() {
        return account;
    }

    public void setAccount(Account account) {
        this.account = account;
    }

    public String getGuideCode() {
        return guideCode;
    }

    public void setGuideCode(String guideCode) {
        this.guideCode = guideCode;
    }

    public String getLicenseUrl() {
        return licenseUrl;
    }

    public void setLicenseUrl(String licenseUrl) {
        this.licenseUrl = licenseUrl;
    }

    public TourGuideStatus getStatus() {
        return status;
    }

    public void setStatus(TourGuideStatus status) {
        this.status = status;
    }

    public Map<String, Object> getAttrs() {
        return attrs;
    }

    public void setAttrs(Map<String, Object> attrs) {
        this.attrs = attrs != null ? attrs : new HashMap<>();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

package com.ventourkids.features.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * Unified profile row for all account roles (replaces 8 legacy *_profiles tables).
 * role_type values: ADMIN, SALES_STAFF, TOUR_GUIDE, TOUR_MANAGER, TOUR_OPERATOR_STAFF,
 * TEACHER, PARENT, SCHOOL_REP.
 */
@Entity
@Table(name = "user_profiles")
public class UserProfile {
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_SALES_STAFF = "SALES_STAFF";
    public static final String ROLE_TOUR_GUIDE = "TOUR_GUIDE";
    public static final String ROLE_TOUR_MANAGER = "TOUR_MANAGER";
    public static final String ROLE_TOUR_OPERATOR_STAFF = "TOUR_OPERATOR_STAFF";
    public static final String ROLE_TEACHER = "TEACHER";
    public static final String ROLE_PARENT = "PARENT";
    public static final String ROLE_SCHOOL_REP = "SCHOOL_REP";

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Column(name = "role_type", nullable = false, length = 40)
    private String roleType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_id")
    private School school;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    @Column(length = 150)
    private String department;

    @Column(name = "full_name", length = 150)
    private String fullName;

    @Column(name = "position_title", length = 150)
    private String positionTitle;

    @Column(name = "participation_reason", length = 1000)
    private String participationReason;

    @Column(name = "created_by_account_id")
    private UUID createdByAccountId;

    @Column(name = "guide_code", length = 20)
    private String guideCode;

    @Column(name = "license_url", length = 500)
    private String licenseUrl;

    @Column(length = 20)
    private String status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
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
        if (attrs == null) {
            attrs = new HashMap<>();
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

    public Account getAccount() {
        return account;
    }

    public void setAccount(Account account) {
        this.account = account;
    }

    public String getRoleType() {
        return roleType;
    }

    public void setRoleType(String roleType) {
        this.roleType = roleType;
    }

    public School getSchool() {
        return school;
    }

    public void setSchool(School school) {
        this.school = school;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPositionTitle() {
        return positionTitle;
    }

    public void setPositionTitle(String positionTitle) {
        this.positionTitle = positionTitle;
    }

    public String getParticipationReason() {
        return participationReason;
    }

    public void setParticipationReason(String participationReason) {
        this.participationReason = participationReason;
    }

    public UUID getCreatedByAccountId() {
        return createdByAccountId;
    }

    public void setCreatedByAccountId(UUID createdByAccountId) {
        this.createdByAccountId = createdByAccountId;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Map<String, Object> getAttrs() {
        return attrs;
    }

    public void setAttrs(Map<String, Object> attrs) {
        this.attrs = attrs;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

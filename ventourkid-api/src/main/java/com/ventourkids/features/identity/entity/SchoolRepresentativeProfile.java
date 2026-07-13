package com.ventourkids.features.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents the school representative-specific profile for an account.
 *
 * ADR-ALT-01 (2026-07-09, thử nghiệm — chờ auth-dev sign-off): {@code account} giờ NULLABLE.
 * Profile không tài khoản ("managed") = người liên hệ của trường KHÔNG dùng hệ thống, do Sales
 * tạo cho luồng booking kênh OFFLINE; dữ liệu người liên hệ (fullName/positionTitle/phone/email)
 * vốn đã nằm trên bảng này. Khi trường onboard: gắn account vào profile có sẵn (không migrate).
 * LƯU Ý consumer: mọi query giả định account non-null phải tự lọc {@code account IS NOT NULL}.
 */
@Entity
@Table(name = "school_representative_profiles")
public class SchoolRepresentativeProfile {
    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "account_id", nullable = true, unique = true)
    private Account account;

    /** Audit: account (sale) đã tạo profile managed này — null với profile thường (tự đăng ký). */
    @Column(name = "created_by_account_id")
    private UUID createdByAccountId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "position_title", nullable = false, length = 150)
    private String positionTitle;

    @Column(length = 150)
    private String department;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    @Column(name = "participation_reason", length = 1000)
    private String participationReason;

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

    public Account getAccount() {
        return account;
    }

    public void setAccount(Account account) {
        this.account = account;
    }

    public UUID getCreatedByAccountId() {
        return createdByAccountId;
    }

    public void setCreatedByAccountId(UUID createdByAccountId) {
        this.createdByAccountId = createdByAccountId;
    }

    public School getSchool() {
        return school;
    }

    public void setSchool(School school) {
        this.school = school;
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

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getParticipationReason() {
        return participationReason;
    }

    public void setParticipationReason(String participationReason) {
        this.participationReason = participationReason;
    }
}

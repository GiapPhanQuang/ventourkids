package com.ventourkids.features.roster.entity;

import com.ventourkids.features.roster.service.AesStringConverter;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/**
 * Operation-plan-scoped accompanying adult (teacher / parent / guide / medical).
 * PII is encrypted; vehicle assignment happens later via operation_vehicle_id.
 */
@Entity
@Table(name = "booking_roster_accompanying")
public class BookingRosterAccompanying implements Persistable<UUID> {
    @Id
    private UUID id;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    // Nullable (V55, 2026-07-24) — dòng nhập tay (operator tự thêm HDV không thuộc biên chế công
    // ty, không qua Excel) không có batch import thật; null nghĩa là "tự thêm", không phải lỗi dữ liệu.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "import_batch_id")
    private RosterImportBatch importBatch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operation_plan_id", nullable = false)
    private OperationPlan operationPlan;

    @Column(name = "row_number")
    private Integer rowNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "participant_role", nullable = false, length = 30)
    private AccompanyingParticipantRole participantRole;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "full_name_encrypted", nullable = false, length = 512)
    private String fullNameEncrypted;

    @Column(name = "full_name_masked", length = 160)
    private String fullNameMasked;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "phone_encrypted", length = 255)
    private String phoneEncrypted;

    @Column(name = "phone_masked", length = 20)
    private String phoneMasked;

    @Column(name = "phone_hash", length = 128)
    private String phoneHash;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "email_encrypted", length = 512)
    private String emailEncrypted;

    @Column(name = "accompanying_identity_hash", nullable = false, length = 128)
    private String accompanyingIdentityHash;

    @Column(name = "assigned_class_name", length = 80)
    private String assignedClassName;

    @Column(name = "operation_vehicle_id")
    private UUID operationVehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "roster_status", nullable = false, length = 32)
    private AccompanyingRosterStatus rosterStatus = AccompanyingRosterStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_provision_status", nullable = false, length = 30)
    private AccompanyingProvisionStatus accountProvisionStatus = AccompanyingProvisionStatus.PENDING;

    @Column(name = "retention_expires_at", nullable = false)
    private Instant retentionExpiresAt;

    @Column(name = "anonymized_at")
    private Instant anonymizedAt;

    @Column(name = "account_id")
    private UUID accountId;

    @Column(name = "user_profile_id")
    private UUID userProfileId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Transient
    private boolean isNew = true;

    protected BookingRosterAccompanying() {
    }

    public BookingRosterAccompanying(OperationPlan operationPlan,
                                     UUID schoolId,
                                     RosterImportBatch importBatch,
                                     Integer rowNumber,
                                     AccompanyingParticipantRole participantRole,
                                     String fullName,
                                     String phone,
                                     String phoneHash,
                                     String accompanyingIdentityHash,
                                     String assignedClassName,
                                     Instant retentionExpiresAt) {
        this(operationPlan, schoolId, importBatch, rowNumber, participantRole, fullName, phone, null,
                phoneHash, accompanyingIdentityHash, assignedClassName, retentionExpiresAt);
    }

    public BookingRosterAccompanying(OperationPlan operationPlan,
                                     UUID schoolId,
                                     RosterImportBatch importBatch,
                                     Integer rowNumber,
                                     AccompanyingParticipantRole participantRole,
                                     String fullName,
                                     String phone,
                                     String email,
                                     String phoneHash,
                                     String accompanyingIdentityHash,
                                     String assignedClassName,
                                     Instant retentionExpiresAt) {
        this.id = UUID.randomUUID();
        this.operationPlan = operationPlan;
        this.schoolId = schoolId;
        this.importBatch = importBatch;
        this.rowNumber = rowNumber;
        this.participantRole = participantRole;
        this.fullNameEncrypted = fullName;
        this.fullNameMasked = maskName(fullName);
        this.phoneEncrypted = blankToNull(phone);
        this.phoneMasked = maskPhone(phone);
        this.phoneHash = blankToNull(phoneHash);
        this.emailEncrypted = blankToNull(email);
        this.accompanyingIdentityHash = accompanyingIdentityHash;
        this.assignedClassName = blankToNull(assignedClassName);
        this.retentionExpiresAt = retentionExpiresAt;
    }

    public void updateFromImport(RosterImportBatch importBatch,
                                 Integer rowNumber,
                                 AccompanyingParticipantRole participantRole,
                                 String fullName,
                                 String phone,
                                 String phoneHash,
                                 String accompanyingIdentityHash,
                                 String assignedClassName,
                                 Instant retentionExpiresAt) {
        updateFromImport(importBatch, rowNumber, participantRole, fullName, phone, null, phoneHash,
                accompanyingIdentityHash, assignedClassName, retentionExpiresAt);
    }

    public void updateFromImport(RosterImportBatch importBatch,
                                 Integer rowNumber,
                                 AccompanyingParticipantRole participantRole,
                                 String fullName,
                                 String phone,
                                 String email,
                                 String phoneHash,
                                 String accompanyingIdentityHash,
                                 String assignedClassName,
                                 Instant retentionExpiresAt) {
        this.importBatch = importBatch;
        this.rowNumber = rowNumber;
        this.participantRole = participantRole;
        this.fullNameEncrypted = fullName;
        this.fullNameMasked = maskName(fullName);
        this.phoneEncrypted = blankToNull(phone);
        this.phoneMasked = maskPhone(phone);
        this.phoneHash = blankToNull(phoneHash);
        this.emailEncrypted = blankToNull(email);
        this.accompanyingIdentityHash = accompanyingIdentityHash;
        this.assignedClassName = blankToNull(assignedClassName);
        this.retentionExpiresAt = retentionExpiresAt;
        this.rosterStatus = AccompanyingRosterStatus.ACTIVE;
        this.updatedAt = Instant.now();
    }

    /** Updates roster-owned fields without changing account linkage, vehicle assignment, or import provenance. */
    public void updateManualDetails(AccompanyingParticipantRole participantRole,
                                    String fullName,
                                    String phone,
                                    String phoneHash,
                                    String accompanyingIdentityHash,
                                    String assignedClassName) {
        updateManualDetails(participantRole, fullName, phone, null, phoneHash, accompanyingIdentityHash,
                assignedClassName);
    }

    public void updateManualDetails(AccompanyingParticipantRole participantRole,
                                    String fullName,
                                    String phone,
                                    String email,
                                    String phoneHash,
                                    String accompanyingIdentityHash,
                                    String assignedClassName) {
        this.participantRole = participantRole;
        this.fullNameEncrypted = fullName;
        this.fullNameMasked = maskName(fullName);
        this.phoneEncrypted = blankToNull(phone);
        this.phoneMasked = maskPhone(phone);
        this.phoneHash = blankToNull(phoneHash);
        this.emailEncrypted = blankToNull(email);
        this.accompanyingIdentityHash = accompanyingIdentityHash;
        this.assignedClassName = blankToNull(assignedClassName);
        this.updatedAt = Instant.now();
    }

    public void anonymize(Instant anonymizedAt) {
        this.fullNameEncrypted = "ANONYMIZED";
        this.fullNameMasked = "Anonymized";
        this.phoneEncrypted = null;
        this.phoneMasked = null;
        this.phoneHash = null;
        this.emailEncrypted = null;
        this.assignedClassName = null;
        this.rosterStatus = AccompanyingRosterStatus.ANONYMIZED;
        this.anonymizedAt = anonymizedAt;
        this.updatedAt = anonymizedAt;
    }

    public void markDeleted(Instant deletedAt) {
        this.rosterStatus = AccompanyingRosterStatus.DELETED;
        this.updatedAt = deletedAt;
    }

    /**
     * Links this row to a registry {@code TourGuideProfile} (either an existing one the operator
     * picked, or one just auto-provisioned for a brand-new guide) — see
     * {@code BookingRosterAccompanyingService.addGuideToPlan} (2026-07-24).
     */
    public void linkAccount(UUID accountId, UUID userProfileId, AccompanyingProvisionStatus provisionStatus) {
        this.accountId = accountId;
        this.userProfileId = userProfileId;
        this.accountProvisionStatus = provisionStatus;
        this.updatedAt = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public UUID getBookingId() {
        return operationPlan.getBookingId();
    }

    public UUID getOperationPlanId() {
        return operationPlan.getId();
    }

    public UUID getSchoolId() {
        return schoolId;
    }

    public RosterImportBatch getImportBatch() {
        return importBatch;
    }

    public Integer getRowNumber() {
        return rowNumber;
    }

    public AccompanyingParticipantRole getParticipantRole() {
        return participantRole;
    }

    public String getFullName() {
        return fullNameEncrypted;
    }

    public String getFullNameMasked() {
        return fullNameMasked;
    }

    public String getPhone() {
        return phoneEncrypted;
    }

    public String getPhoneMasked() {
        return phoneMasked;
    }

    public String getPhoneHash() {
        return phoneHash;
    }

    public String getEmail() {
        return emailEncrypted;
    }

    public String getAccompanyingIdentityHash() {
        return accompanyingIdentityHash;
    }

    public String getAssignedClassName() {
        return assignedClassName;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }

    public AccompanyingRosterStatus getRosterStatus() {
        return rosterStatus;
    }

    public AccompanyingProvisionStatus getAccountProvisionStatus() {
        return accountProvisionStatus;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getUserProfileId() {
        return userProfileId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    private String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        String normalized = fullName.trim().replaceAll("\\s+", " ");
        if (normalized.length() <= 2) {
            return "*".repeat(normalized.length());
        }
        return normalized.charAt(0) + "***" + normalized.charAt(normalized.length() - 1);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() <= 4) {
            return "****";
        }
        return "*".repeat(Math.max(0, digits.length() - 4)) + digits.substring(digits.length() - 4);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

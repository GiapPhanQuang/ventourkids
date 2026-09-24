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
import jakarta.persistence.Transient;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Operation-plan-scoped roster row. Student PII is retained only for the booking retention window.
 * Vehicle assignment is stored in {@code operation_vehicle_rosters}, not on this table.
 */
@Entity
@Table(name = "booking_roster_students")
public class BookingRosterStudent implements Persistable<UUID> {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operation_plan_id", nullable = false)
    private OperationPlan operationPlan;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "import_batch_id", nullable = false)
    private RosterImportBatch importBatch;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "full_name_encrypted", nullable = false, length = 512)
    private String fullNameEncrypted;

    @Column(name = "full_name_masked", length = 160)
    private String fullNameMasked;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "date_of_birth_encrypted")
    private String dateOfBirthEncrypted;

    @Column(length = 20)
    private String gender;

    @Column(name = "student_code_hash", length = 128)
    private String studentCodeHash;

    @Column(name = "roster_identity_hash", nullable = false, length = 128)
    private String rosterIdentityHash;

    @Column(name = "class_name", nullable = false, length = 80)
    private String className;

    @Column(name = "normalized_class_name", nullable = false, length = 80)
    private String normalizedClassName;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "parent_name_encrypted", length = 512)
    private String parentNameEncrypted;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "parent_phone_encrypted")
    private String parentPhoneEncrypted;

    @Column(name = "parent_phone_masked", length = 32)
    private String parentPhoneMasked;

    @Column(name = "parent_phone_hash", length = 128)
    private String parentPhoneHash;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "parent_email_encrypted", length = 512)
    private String parentEmailEncrypted;

    @Column(name = "parent_email_hash", length = 128)
    private String parentEmailHash;

    @Column(name = "identity_number_hash", length = 128)
    private String identityNumberHash;

    @Column(name = "fallback_key_hash", length = 128)
    private String fallbackKeyHash;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "notes_encrypted", length = 1000)
    private String notesEncrypted;

    @Enumerated(EnumType.STRING)
    @Column(name = "roster_status", nullable = false, length = 32)
    private RosterStatus rosterStatus = RosterStatus.ACTIVE;

    @Column(name = "retention_expires_at", nullable = false)
    private Instant retentionExpiresAt;

    @Column(name = "anonymized_at")
    private Instant anonymizedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "face_samples", columnDefinition = "jsonb")
    private List<Map<String, Object>> faceSamples = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Transient
    private boolean isNew = true;

    protected BookingRosterStudent() {
    }

    public BookingRosterStudent(OperationPlan operationPlan,
                                UUID schoolId,
                                RosterImportBatch importBatch,
                                int rowNumber,
                                String fullName,
                                String dateOfBirth,
                                String gender,
                                String studentCodeHash,
                                String rosterIdentityHash,
                                String className,
                                String normalizedClassName,
                                String parentName,
                                String parentPhone,
                                String parentPhoneHash,
                                String parentEmail,
                                String parentEmailHash,
                                String identityNumberHash,
                                String fallbackKeyHash,
                                String notes,
                                Instant retentionExpiresAt) {
        this.id = UUID.randomUUID();
        this.operationPlan = operationPlan;
        this.schoolId = schoolId;
        this.importBatch = importBatch;
        this.rowNumber = rowNumber;
        this.fullNameEncrypted = fullName;
        this.fullNameMasked = maskName(fullName);
        this.dateOfBirthEncrypted = blankToNull(dateOfBirth);
        this.gender = blankToNull(gender);
        this.studentCodeHash = blankToNull(studentCodeHash);
        this.rosterIdentityHash = rosterIdentityHash;
        this.className = className;
        this.normalizedClassName = normalizedClassName;
        this.parentNameEncrypted = blankToNull(parentName);
        this.parentPhoneEncrypted = blankToNull(parentPhone);
        this.parentPhoneMasked = maskPhone(parentPhone);
        this.parentPhoneHash = blankToNull(parentPhoneHash);
        this.parentEmailEncrypted = blankToNull(parentEmail);
        this.parentEmailHash = blankToNull(parentEmailHash);
        this.identityNumberHash = blankToNull(identityNumberHash);
        this.fallbackKeyHash = blankToNull(fallbackKeyHash);
        this.notesEncrypted = blankToNull(notes);
        this.retentionExpiresAt = retentionExpiresAt;
    }

    public BookingRosterStudent(OperationPlan operationPlan,
                                UUID schoolId,
                                RosterImportBatch importBatch,
                                int rowNumber,
                                String fullName,
                                String dateOfBirth,
                                String gender,
                                String studentCodeHash,
                                String rosterIdentityHash,
                                String className,
                                String normalizedClassName,
                                String parentName,
                                String parentPhone,
                                String notes,
                                Instant retentionExpiresAt) {
        this(operationPlan, schoolId, importBatch, rowNumber, fullName, dateOfBirth, gender, studentCodeHash,
                rosterIdentityHash, className, normalizedClassName, parentName, parentPhone, null, null, null, null, null, notes,
                retentionExpiresAt);
    }

    public void anonymize(Instant anonymizedAt) {
        this.fullNameEncrypted = "ANONYMIZED";
        this.fullNameMasked = "Anonymized";
        this.dateOfBirthEncrypted = null;
        this.gender = null;
        this.studentCodeHash = null;
        this.parentNameEncrypted = null;
        this.parentPhoneEncrypted = null;
        this.parentPhoneMasked = null;
        this.parentPhoneHash = null;
        this.parentEmailEncrypted = null;
        this.parentEmailHash = null;
        this.identityNumberHash = null;
        this.fallbackKeyHash = null;
        this.notesEncrypted = null;
        this.rosterStatus = RosterStatus.ANONYMIZED;
        this.anonymizedAt = anonymizedAt;
        this.updatedAt = anonymizedAt;
    }

    public void markDeleted(Instant deletedAt) {
        this.rosterStatus = RosterStatus.DELETED;
        this.updatedAt = deletedAt;
    }

    public void updateFromImport(RosterImportBatch importBatch,
                                 int rowNumber,
                                 String fullName,
                                 String dateOfBirth,
                                 String gender,
                                 String studentCodeHash,
                                 String rosterIdentityHash,
                                 String className,
                                 String normalizedClassName,
                                 String parentName,
                                 String parentPhone,
                                 String parentPhoneHash,
                                 String parentEmail,
                                 String parentEmailHash,
                                 String identityNumberHash,
                                 String fallbackKeyHash,
                                 String notes,
                                 Instant retentionExpiresAt) {
        this.importBatch = importBatch;
        this.rowNumber = rowNumber;
        this.fullNameEncrypted = fullName;
        this.fullNameMasked = maskName(fullName);
        this.dateOfBirthEncrypted = blankToNull(dateOfBirth);
        this.gender = blankToNull(gender);
        this.studentCodeHash = blankToNull(studentCodeHash);
        this.rosterIdentityHash = rosterIdentityHash;
        this.className = className;
        this.normalizedClassName = normalizedClassName;
        this.parentNameEncrypted = blankToNull(parentName);
        this.parentPhoneEncrypted = blankToNull(parentPhone);
        this.parentPhoneMasked = maskPhone(parentPhone);
        this.parentPhoneHash = blankToNull(parentPhoneHash);
        this.parentEmailEncrypted = blankToNull(parentEmail);
        this.parentEmailHash = blankToNull(parentEmailHash);
        this.identityNumberHash = blankToNull(identityNumberHash);
        this.fallbackKeyHash = blankToNull(fallbackKeyHash);
        this.notesEncrypted = blankToNull(notes);
        this.retentionExpiresAt = retentionExpiresAt;
        this.updatedAt = Instant.now();
    }

    public void updateFromImport(RosterImportBatch importBatch,
                                 int rowNumber,
                                 String fullName,
                                 String dateOfBirth,
                                 String gender,
                                 String studentCodeHash,
                                 String rosterIdentityHash,
                                 String className,
                                 String normalizedClassName,
                                 String parentName,
                                 String parentPhone,
                                 String notes,
                                 Instant retentionExpiresAt) {
        updateFromImport(importBatch, rowNumber, fullName, dateOfBirth, gender, studentCodeHash, rosterIdentityHash,
                className, normalizedClassName, parentName, parentPhone, null, null, null, null, null, notes, retentionExpiresAt);
    }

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

    public int getRowNumber() {
        return rowNumber;
    }

    public String getFullName() {
        return fullNameEncrypted;
    }

    public String getFullNameMasked() {
        return fullNameMasked;
    }

    public String getDateOfBirth() {
        return dateOfBirthEncrypted;
    }

    public String getGender() {
        return gender;
    }

    public String getClassName() {
        return className;
    }

    public String getNormalizedClassName() {
        return normalizedClassName;
    }

    public RosterStatus getRosterStatus() {
        return rosterStatus;
    }

    public String getRosterIdentityHash() {
        return rosterIdentityHash;
    }

    public String getStudentCodeHash() {
        return studentCodeHash;
    }

    public String getParentName() {
        return parentNameEncrypted;
    }

    public String getParentPhone() {
        return parentPhoneEncrypted;
    }

    public String getParentPhoneMasked() {
        return parentPhoneMasked;
    }

    public String getParentPhoneHash() {
        return parentPhoneHash;
    }

    public String getParentEmail() {
        return parentEmailEncrypted;
    }

    public String getParentEmailHash() {
        return parentEmailHash;
    }

    public String getIdentityNumberHash() {
        return identityNumberHash;
    }

    public String getFallbackKeyHash() {
        return fallbackKeyHash;
    }

    public String getNotes() {
        return notesEncrypted;
    }

    /**
     * Staff roster note ({@code notes_encrypted}). AES encryption is applied by the
     * {@link AesStringConverter} on persist. Parent medical notes go to
     * {@code roster_student_medical.emergency_note_encrypted} instead.
     */
    public void updateNotes(String notes) {
        this.notesEncrypted = blankToNull(notes);
        this.updatedAt = Instant.now();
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

    public List<Map<String, Object>> getFaceSamples() {
        return faceSamples;
    }

    public void setFaceSamples(List<Map<String, Object>> faceSamples) {
        this.faceSamples = faceSamples != null ? faceSamples : new ArrayList<>();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

package com.ventourkids.features.roster.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import com.ventourkids.features.roster.service.AesStringConverter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Master student record owned by a school and reused across booking rosters.
 */
@Entity
@Table(name = "students")
public class Student {
    @Id
    private UUID id;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @Column(name = "student_code", length = 64)
    private String studentCode;

    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(length = 20)
    private String gender;

    @Column(name = "parent_name", length = 160)
    private String parentName;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "parent_phone_encrypted")
    private String parentPhoneEncrypted;

    @Column(name = "parent_phone_masked", length = 32)
    private String parentPhoneMasked;

    @Column(name = "identity_hash", nullable = false, length = 128)
    private String identityHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @OneToMany(mappedBy = "student")
    private List<StudentClassMembership> memberships = new ArrayList<>();

    @OneToMany(mappedBy = "student")
    private List<BookingRosterStudent> rosterStudents = new ArrayList<>();

    /**
     * Creates an empty JPA student instance.
     */
    protected Student() {
    }

    /**
     * Creates a master student record from a sanitized import row.
     *
     * @param schoolId     owning school identifier
     * @param studentCode  optional school student code
     * @param fullName     student full name
     * @param dateOfBirth  optional date of birth
     * @param gender       optional gender label
     * @param parentName   optional parent name
     * @param parentPhone  optional parent phone
     * @param identityHash stable hash used for fallback matching
     */
    public Student(UUID schoolId, String studentCode, String fullName, LocalDate dateOfBirth, String gender,
                   String parentName, String parentPhone, String identityHash) {
        this.id = UUID.randomUUID();
        this.schoolId = schoolId;
        this.studentCode = studentCode;
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.parentName = parentName;
        this.parentPhoneEncrypted = parentPhone;
        this.parentPhoneMasked = maskPhone(parentPhone);
        this.identityHash = identityHash;
    }

    /**
     * Refreshes non-identifying mutable details from a later import.
     *
     * @param fullName    latest full name
     * @param gender      latest gender label
     * @param parentName  latest parent name
     * @param parentPhone latest parent phone
     */
    public void refreshDetails(String fullName, String gender, String parentName, String parentPhone) {
        this.fullName = fullName;
        this.gender = gender;
        this.parentName = parentName;
        this.parentPhoneEncrypted = parentPhone;
        this.parentPhoneMasked = maskPhone(parentPhone);
        this.updatedAt = Instant.now();
    }

    /**
     * Refreshes non-sensitive profile details without overwriting existing encrypted contact data.
     *
     * @param fullName   latest full name
     * @param gender     latest gender label
     * @param parentName latest parent name
     */
    public void refreshNonSensitiveDetails(String fullName, String gender, String parentName) {
        this.fullName = fullName;
        this.gender = gender;
        this.parentName = parentName;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getSchoolId() {
        return schoolId;
    }

    public String getStudentCode() {
        return studentCode;
    }

    public String getIdentityHash() {
        return identityHash;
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
}

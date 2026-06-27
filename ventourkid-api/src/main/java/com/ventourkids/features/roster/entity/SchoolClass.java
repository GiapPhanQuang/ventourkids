package com.ventourkids.features.roster.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * School class for one school and academic year, normalized to avoid duplicate class names.
 */
@Entity
@Table(name = "school_classes")
public class SchoolClass {
    @Id
    private UUID id;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear;

    @Column(name = "class_name", nullable = false, length = 80)
    private String className;

    @Column(name = "normalized_class_name", nullable = false, length = 80)
    private String normalizedClassName;

    @Column(name = "student_count", nullable = false)
    private int studentCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @OneToMany(mappedBy = "schoolClass")
    private List<StudentClassMembership> memberships = new ArrayList<>();

    @OneToMany(mappedBy = "schoolClass")
    private List<BookingRosterStudent> rosterStudents = new ArrayList<>();

    /**
     * Creates an empty JPA class instance.
     */
    protected SchoolClass() {
    }

    /**
     * Creates a school class.
     *
     * @param schoolId            owning school identifier
     * @param academicYear        academic year label
     * @param className           display class name
     * @param normalizedClassName normalized lookup key
     */
    public SchoolClass(UUID schoolId, String academicYear, String className, String normalizedClassName) {
        this.id = UUID.randomUUID();
        this.schoolId = schoolId;
        this.academicYear = academicYear;
        this.className = className;
        this.normalizedClassName = normalizedClassName;
    }

    /**
     * Increments the cached student count after a new membership is created.
     */
    public void incrementStudentCount() {
        this.studentCount++;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getSchoolId() {
        return schoolId;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public String getClassName() {
        return className;
    }

    public String getNormalizedClassName() {
        return normalizedClassName;
    }

    public int getStudentCount() {
        return studentCount;
    }
}

package com.ventourkids.features.roster.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Links one student to one school class for an academic year.
 */
@Entity
@Table(name = "student_class_memberships")
public class StudentClassMembership {
    @Id
    private UUID id;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private SchoolClass schoolClass;

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * Creates an empty JPA membership instance.
     */
    protected StudentClassMembership() {
    }

    /**
     * Creates a student-class membership.
     *
     * @param schoolId     owning school identifier
     * @param studentId    student identifier
     * @param classId      class identifier
     * @param academicYear academic year label
     */
    public StudentClassMembership(UUID schoolId, Student student, SchoolClass schoolClass, String academicYear) {
        this.id = UUID.randomUUID();
        this.schoolId = schoolId;
        this.student = student;
        this.schoolClass = schoolClass;
        this.academicYear = academicYear;
    }

    public UUID getId() {
        return id;
    }

    public UUID getClassId() {
        return schoolClass.getId();
    }

    public Student getStudent() {
        return student;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }
}

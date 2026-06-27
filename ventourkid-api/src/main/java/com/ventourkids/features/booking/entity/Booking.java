package com.ventourkids.features.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Minimal booking aggregate used by roster imports to attach students to a trip
 * booking.
 */
@Entity
@Table(name = "bookings")
public class Booking {
    @Id
    private UUID id;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear;

    @Column(name = "tour_request_id")
    private UUID tourRequestId;

    @Column(name = "confirmed_by_profile_id")
    private UUID confirmedByProfileId;

    @Column(name = "status", length = 32)
    private String status;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;


    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * Creates an empty JPA booking instance.
     */
    protected Booking() {
    }

    /**
     * Creates a booking reference for imports.
     *
     * @param id       booking identifier
     * @param schoolId owning school identifier
     */
    public Booking(UUID id, UUID schoolId, String academicYear) {
        this.id = id;
        this.schoolId = schoolId;
        this.academicYear = academicYear;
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

}

package com.ventourkids.features.roster.entity;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.service.AesStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Booking roster row linking a booking to a student and class imported from a file row.
 */
@Entity
@Table(name = "booking_roster_students")
public class BookingRosterStudent {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "import_batch_id", nullable = false)
    private RosterImportBatch importBatch;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Convert(converter = AesStringConverter.class)
    @Column(name = "notes_encrypted")
    private String notesEncrypted;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /**
     * Creates an empty JPA booking roster student instance.
     */
    protected BookingRosterStudent() {
    }

    /**
     * Creates a booking roster row.
     *
     * @param bookingId     booking identifier
     * @param studentId     student identifier
     * @param classId       class identifier
     * @param importBatch import batch
     * @param rowNumber     spreadsheet row number
     */
    public BookingRosterStudent(Booking booking, Student student, SchoolClass schoolClass, RosterImportBatch importBatch,
                                int rowNumber, String notes) {
        this.id = UUID.randomUUID();
        this.booking = booking;
        this.student = student;
        this.schoolClass = schoolClass;
        this.importBatch = importBatch;
        this.rowNumber = rowNumber;
        this.notesEncrypted = notes == null || notes.isBlank() ? null : notes.trim();
    }

    public UUID getId() {
        return id;
    }
}

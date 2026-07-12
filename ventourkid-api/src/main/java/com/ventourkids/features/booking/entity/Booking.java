package com.ventourkids.features.booking.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Booking Request — central aggregate of the Sales &amp; Booking bounded context (ADR-01).
 * Proposal data is NOT embedded here; see {@link BookingVersion} (ADR-02).
 * Cross-bounded-context references (school representative, sales staff, tour package)
 * are kept as plain UUID columns, not JPA relations, to avoid coupling this aggregate
 * to the Identity &amp; Access and Tour Package Management bounded contexts.
 */
@Entity
@Table(name = "bookings")
public class Booking {
    @Id
    private UUID id;

    @Column(name = "school_representative_profile_id", nullable = false)
    private UUID schoolRepresentativeProfileId;

    /** Nullable — Tour Package Management module chưa tồn tại; booking có thể tạo trước khi gắn gói tour. */
    @Column(name = "tour_package_id")
    private UUID tourPackageId;

    @Column(name = "sales_staff_profile_id")
    private UUID salesStaffProfileId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private BookingStatus status = BookingStatus.DRAFT;

    /** Kênh của booking (ADR-ALT-01). ColumnDefault để ddl-auto backfill 'ONLINE' cho row cũ. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @org.hibernate.annotations.ColumnDefault("'ONLINE'")
    private BookingChannel channel = BookingChannel.ONLINE;

    @Column(name = "expected_student_count", nullable = false)
    private int expectedStudentCount;

    @Column(name = "target_grade", length = 40)
    private String targetGrade;

    @Column(name = "desired_tour_date", nullable = false)
    private LocalDate desiredTourDate;

    @Column(name = "special_requirements", length = 2000)
    private String specialRequirements;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BookingVersion> versions = new ArrayList<>();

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

    public UUID getSchoolRepresentativeProfileId() {
        return schoolRepresentativeProfileId;
    }

    public void setSchoolRepresentativeProfileId(UUID schoolRepresentativeProfileId) {
        this.schoolRepresentativeProfileId = schoolRepresentativeProfileId;
    }

    public UUID getTourPackageId() {
        return tourPackageId;
    }

    public void setTourPackageId(UUID tourPackageId) {
        this.tourPackageId = tourPackageId;
    }

    public UUID getSalesStaffProfileId() {
        return salesStaffProfileId;
    }

    public void setSalesStaffProfileId(UUID salesStaffProfileId) {
        this.salesStaffProfileId = salesStaffProfileId;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public BookingChannel getChannel() {
        return channel;
    }

    public void setChannel(BookingChannel channel) {
        this.channel = channel;
    }

    public int getExpectedStudentCount() {
        return expectedStudentCount;
    }

    public void setExpectedStudentCount(int expectedStudentCount) {
        this.expectedStudentCount = expectedStudentCount;
    }

    public String getTargetGrade() {
        return targetGrade;
    }

    public void setTargetGrade(String targetGrade) {
        this.targetGrade = targetGrade;
    }

    public LocalDate getDesiredTourDate() {
        return desiredTourDate;
    }

    public void setDesiredTourDate(LocalDate desiredTourDate) {
        this.desiredTourDate = desiredTourDate;
    }

    public String getSpecialRequirements() {
        return specialRequirements;
    }

    public void setSpecialRequirements(String specialRequirements) {
        this.specialRequirements = specialRequirements;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<BookingVersion> getVersions() {
        return versions;
    }
}

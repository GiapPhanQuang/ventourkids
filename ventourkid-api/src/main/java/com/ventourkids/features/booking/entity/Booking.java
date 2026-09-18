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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Booking Request aggregate for sales, booking, and roster import workflows.
 */
@Entity
@Table(name = "bookings")
public class Booking {
    @Id
    private UUID id;

    @Column(name = "school_representative_profile_id", nullable = false)
    private UUID schoolRepresentativeProfileId;

    @Column(name = "school_id")
    private UUID schoolId;

    @Column(name = "academic_year", length = 20)
    private String academicYear;

    @Column(name = "tour_request_id")
    private UUID tourRequestId;

    @Column(name = "confirmed_by_profile_id")
    private UUID confirmedByProfileId;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "tour_package_id")
    private UUID tourPackageId;

    @Column(name = "sales_staff_profile_id")
    private UUID salesStaffProfileId;

    /**
     * ADR-ALT-ASSIGN: Sale gốc tạo booking OFFLINE. Cố định sau khi tạo — không bao giờ
     * thay đổi khi chuyển giao. Dùng để tính hoa hồng / KPI cho người khai thác khách hàng.
     */
    @Column(name = "created_by_sales_profile_id")
    private UUID createdBySalesProfileId;

    /**
     * ADR-ALT-ASSIGN: Danh sách ID Sales Staff đã từ chối booking này.
     * Thuật toán auto-assign loại trừ những người này khi tìm người tiếp theo.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "declined_by_sales_ids", columnDefinition = "jsonb")
    private List<UUID> declinedBySalesIds = new ArrayList<>();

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

    @Column(name = "expected_teacher_count", nullable = false)
    private int expectedTeacherCount;

    @Column(name = "expected_parent_count", nullable = false)
    private int expectedParentCount;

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

    public Booking() {
    }

    public Booking(UUID id, UUID schoolId, String academicYear) {
        this.id = id;
        this.schoolId = schoolId;
        this.academicYear = academicYear;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = now;
        }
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

    public UUID getSchoolId() {
        return schoolId;
    }

    public void setSchoolId(UUID schoolId) {
        this.schoolId = schoolId;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public UUID getTourRequestId() {
        return tourRequestId;
    }

    public void setTourRequestId(UUID tourRequestId) {
        this.tourRequestId = tourRequestId;
    }

    public UUID getConfirmedByProfileId() {
        return confirmedByProfileId;
    }

    public void setConfirmedByProfileId(UUID confirmedByProfileId) {
        this.confirmedByProfileId = confirmedByProfileId;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(Instant confirmedAt) {
        this.confirmedAt = confirmedAt;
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

    public int getExpectedTeacherCount() {
        return expectedTeacherCount;
    }

    public void setExpectedTeacherCount(int expectedTeacherCount) {
        this.expectedTeacherCount = expectedTeacherCount;
    }

    public int getExpectedParentCount() {
        return expectedParentCount;
    }

    public void setExpectedParentCount(int expectedParentCount) {
        this.expectedParentCount = expectedParentCount;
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

    public UUID getCreatedBySalesProfileId() {
        return createdBySalesProfileId;
    }

    public void setCreatedBySalesProfileId(UUID createdBySalesProfileId) {
        this.createdBySalesProfileId = createdBySalesProfileId;
    }

    public List<UUID> getDeclinedBySalesIds() {
        if (declinedBySalesIds == null) {
            declinedBySalesIds = new ArrayList<>();
        }
        return declinedBySalesIds;
    }

    public void setDeclinedBySalesIds(List<UUID> declinedBySalesIds) {
        this.declinedBySalesIds = declinedBySalesIds != null ? declinedBySalesIds : new ArrayList<>();
    }
}

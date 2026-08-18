package com.ventourkids.features.booking.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A single, versioned proposal/quote for a Booking. Once {@link BookingVersionStatus#ACCEPTED},
 * a version is immutable (BR-112) — any change requires a new BookingVersion with an
 * incremented versionNo, not an UPDATE of this row. See ADR-02.
 */
@Entity
@Table(name = "booking_versions")
public class BookingVersion {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(name = "representative_full_name", length = 200)
    private String representativeFullName;

    @Column(name = "representative_gender", length = 20)
    private String representativeGender;

    @Column(name = "position_title", length = 100)
    private String positionTitle;

    @Column(name = "number_of_students", nullable = false)
    private int numberOfStudents;

    @Column(name = "number_of_teachers", nullable = false)
    private int numberOfTeachers;

    @Column(name = "number_of_parents", nullable = false)
    private int numberOfParents;

    @Column(name = "number_of_tour_guides", nullable = false)
    private int numberOfTourGuides = 0;

    @Column(name = "number_of_trackers")
    private int numberOfTrackers;

    /**
     * @deprecated Từ ADR-BOOKING-multiple-vehicle-types-in-proposal: một chuyến có thể có nhiều loại xe —
     *     dùng {@link #vehicles}. Cột này giữ lại để đọc dữ liệu cũ và cho template còn dùng
     *     {{so_xe}}; khi tạo đề xuất mới nó = tổng số lượng các dòng xe (back-compat hiển thị).
     */
    @Deprecated
    @Column(name = "number_of_vehicles", nullable = false)
    @org.hibernate.annotations.ColumnDefault("0")
    private int numberOfVehicles;

    /** @deprecated xem {@link #vehicles}; = tóm tắt các loại xe cho template còn dùng {{loai_xe}}. */
    @Deprecated
    @Column(name = "vehicle_type", length = 100)
    private String vehicleType;

    @Column(name = "price_per_student", nullable = false, precision = 14, scale = 2)
    private BigDecimal pricePerStudent;

    /** Deposit as a percentage of (pricePerStudent × numberOfStudents). See depositAmount for the snapshot value. */
    @Column(name = "deposit_percent", precision = 5, scale = 2)
    private BigDecimal depositPercent;

    @Column(name = "deposit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal depositAmount;

    /** Free-form extra info shown to the school (price inclusions/exclusions, terms, notes...). Was "paymentTerms". */
    @Column(name = "other_info", length = 2000)
    private String otherInfo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private BookingVersionStatus status = BookingVersionStatus.SENT;

    /** Audit nguồn quyết định khi version rời SENT (ADR-ALT-02) — null khi còn SENT. */
    @Enumerated(EnumType.STRING)
    @Column(name = "decision_source", length = 30)
    private ProposalDecisionSource decisionSource;

    @Column(name = "decision_note", length = 1000)
    private String decisionNote;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "itinerary", nullable = false, columnDefinition = "jsonb")
    private List<BookingItineraryItem> itineraryItems = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "additional_items", nullable = false, columnDefinition = "jsonb")
    private List<BookingAdditionalItem> additionalItems = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vehicles", nullable = false, columnDefinition = "jsonb")
    private List<BookingVersionVehicle> vehicles = new ArrayList<>();

    @OneToMany(mappedBy = "bookingVersion", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Contract> contracts = new ArrayList<>();

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    public ProposalDecisionSource getDecisionSource() {
        return decisionSource;
    }

    public void setDecisionSource(ProposalDecisionSource decisionSource) {
        this.decisionSource = decisionSource;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public void setDecisionNote(String decisionNote) {
        this.decisionNote = decisionNote;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Instant decidedAt) {
        this.decidedAt = decidedAt;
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

    public Booking getBooking() {
        return booking;
    }

    public void setBooking(Booking booking) {
        this.booking = booking;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(int versionNo) {
        this.versionNo = versionNo;
    }

    public String getRepresentativeFullName() {
        return representativeFullName;
    }

    public void setRepresentativeFullName(String representativeFullName) {
        this.representativeFullName = representativeFullName;
    }

    public String getRepresentativeGender() {
        return representativeGender;
    }

    public void setRepresentativeGender(String representativeGender) {
        this.representativeGender = representativeGender;
    }

    public String getPositionTitle() {
        return positionTitle;
    }

    public void setPositionTitle(String positionTitle) {
        this.positionTitle = positionTitle;
    }

    public int getNumberOfStudents() {
        return numberOfStudents;
    }

    public void setNumberOfStudents(int numberOfStudents) {
        this.numberOfStudents = numberOfStudents;
    }

    public int getNumberOfTeachers() {
        return numberOfTeachers;
    }

    public void setNumberOfTeachers(int numberOfTeachers) {
        this.numberOfTeachers = numberOfTeachers;
    }

    public int getNumberOfParents() {
        return numberOfParents;
    }

    public void setNumberOfParents(int numberOfParents) {
        this.numberOfParents = numberOfParents;
    }

    public int getNumberOfTourGuides() {
        return numberOfTourGuides;
    }

    public void setNumberOfTourGuides(int numberOfTourGuides) {
        this.numberOfTourGuides = numberOfTourGuides;
    }

    public int getNumberOfTrackers() {
        return numberOfTrackers;
    }

    public void setNumberOfTrackers(int numberOfTrackers) {
        this.numberOfTrackers = numberOfTrackers;
    }

    public int getNumberOfVehicles() {
        return numberOfVehicles;
    }

    public void setNumberOfVehicles(int numberOfVehicles) {
        this.numberOfVehicles = numberOfVehicles;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public void setVehicleType(String vehicleType) {
        this.vehicleType = vehicleType;
    }

    public BigDecimal getPricePerStudent() {
        return pricePerStudent;
    }

    public void setPricePerStudent(BigDecimal pricePerStudent) {
        this.pricePerStudent = pricePerStudent;
    }

    public BigDecimal getDepositPercent() {
        return depositPercent;
    }

    public void setDepositPercent(BigDecimal depositPercent) {
        this.depositPercent = depositPercent;
    }

    public BigDecimal getDepositAmount() {
        return depositAmount;
    }

    public void setDepositAmount(BigDecimal depositAmount) {
        this.depositAmount = depositAmount;
    }

    public String getOtherInfo() {
        return otherInfo;
    }

    public void setOtherInfo(String otherInfo) {
        this.otherInfo = otherInfo;
    }

    public BookingVersionStatus getStatus() {
        return status;
    }

    public void setStatus(BookingVersionStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<BookingItineraryItem> getItineraryItems() {
        return itineraryItems;
    }

    public void setItineraryItems(List<BookingItineraryItem> itineraryItems) {
        this.itineraryItems = itineraryItems != null ? itineraryItems : new ArrayList<>();
    }

    public List<BookingAdditionalItem> getAdditionalItems() {
        return additionalItems;
    }

    public void setAdditionalItems(List<BookingAdditionalItem> additionalItems) {
        this.additionalItems = additionalItems != null ? additionalItems : new ArrayList<>();
    }

    public List<BookingVersionVehicle> getVehicles() {
        return vehicles;
    }

    public void setVehicles(List<BookingVersionVehicle> vehicles) {
        this.vehicles = vehicles != null ? vehicles : new ArrayList<>();
    }

    public List<Contract> getContracts() {
        return contracts;
    }
}

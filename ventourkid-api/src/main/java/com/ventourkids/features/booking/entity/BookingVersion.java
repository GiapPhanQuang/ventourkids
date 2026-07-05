package com.ventourkids.features.booking.entity;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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

    @Column(name = "number_of_tour_guides")
    private int numberOfTourGuides;

    @Column(name = "number_of_trackers")
    private int numberOfTrackers;

    @Column(name = "price_per_student", nullable = false, precision = 14, scale = 2)
    private BigDecimal pricePerStudent;

    @Column(name = "deposit_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal depositAmount;

    @Column(name = "payment_due_date", nullable = false)
    private LocalDate paymentDueDate;

    @Column(name = "proposal_valid_until", nullable = false)
    private LocalDate proposalValidUntil;

    @Column(name = "payment_terms", length = 2000)
    private String paymentTerms;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private BookingVersionStatus status = BookingVersionStatus.SENT;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "bookingVersion", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BookingItineraryItem> itineraryItems = new ArrayList<>();

    @OneToMany(mappedBy = "bookingVersion", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BookingAdditionalItem> additionalItems = new ArrayList<>();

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

    public BigDecimal getPricePerStudent() {
        return pricePerStudent;
    }

    public void setPricePerStudent(BigDecimal pricePerStudent) {
        this.pricePerStudent = pricePerStudent;
    }

    public BigDecimal getDepositAmount() {
        return depositAmount;
    }

    public void setDepositAmount(BigDecimal depositAmount) {
        this.depositAmount = depositAmount;
    }

    public LocalDate getPaymentDueDate() {
        return paymentDueDate;
    }

    public void setPaymentDueDate(LocalDate paymentDueDate) {
        this.paymentDueDate = paymentDueDate;
    }

    public LocalDate getProposalValidUntil() {
        return proposalValidUntil;
    }

    public void setProposalValidUntil(LocalDate proposalValidUntil) {
        this.proposalValidUntil = proposalValidUntil;
    }

    public String getPaymentTerms() {
        return paymentTerms;
    }

    public void setPaymentTerms(String paymentTerms) {
        this.paymentTerms = paymentTerms;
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

    public List<BookingAdditionalItem> getAdditionalItems() {
        return additionalItems;
    }

    public List<Contract> getContracts() {
        return contracts;
    }
}

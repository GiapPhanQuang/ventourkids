package com.ventourkids.management.tourcatalog.entity;

import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/**
 * One stop in a tour package itinerary. Maps ERD table
 * {@code tour_package_itinerary_item}.
 *
 * <p>Two kinds of stop (ADR-BOOKING-student-pickup-dropoff-and-school-anchor,
 * "Lưu ý cho Tour Package", option B):</p>
 * <ul>
 *   <li>{@code kind = NORMAL} — a real catalog Activity via a REAL JPA FK
 *       (same bounded context, ADR-09); {@code activity} is non-null.</li>
 *   <li>{@code kind = PICKUP/DROPOFF} — a GENERIC anchor slot that only carries
 *       the departure/return time. It holds NO activity ({@code activity} is
 *       null) because pickup/dropoff activities are per-school; the concrete
 *       school anchor is resolved by {@link ActivityKind} when a booking is
 *       later created from this package. A reusable template must not embed one
 *       specific school's pickup/dropoff activity.</li>
 * </ul>
 */
@Entity
@Table(name = "tour_package_itinerary_item")
public class TourPackageItineraryItem {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tour_package_id", nullable = false)
    private TourPackage tourPackage;

    /** Day index within the package template (1-based). */
    @Column(name = "day_no", nullable = false)
    private int dayNo = 1;

    /** Clock time on {@link #dayNo}; absolute datetime is materialized at booking time. */
    @Column(name = "time_of_day", nullable = false)
    private LocalTime timeOfDay;

    @Column(length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** Slot type — NORMAL carries an activity; PICKUP/DROPOFF are generic anchor slots. */
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private ActivityKind kind = ActivityKind.NORMAL;

    /** Non-null only when {@link #kind} == NORMAL; null for generic anchor slots. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "activity_id")
    private Activity activity;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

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

    public TourPackage getTourPackage() {
        return tourPackage;
    }

    public void setTourPackage(TourPackage tourPackage) {
        this.tourPackage = tourPackage;
    }

    public int getDayNo() {
        return dayNo;
    }

    public void setDayNo(int dayNo) {
        this.dayNo = dayNo;
    }

    public LocalTime getTimeOfDay() {
        return timeOfDay;
    }

    public void setTimeOfDay(LocalTime timeOfDay) {
        this.timeOfDay = timeOfDay;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public ActivityKind getKind() {
        return kind;
    }

    public void setKind(ActivityKind kind) {
        this.kind = kind;
    }

    public Activity getActivity() {
        return activity;
    }

    public void setActivity(Activity activity) {
        this.activity = activity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

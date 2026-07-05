package com.ventourkids.management.tourcatalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Tag attached to a tour package (ERD table {@code tour_package_tags}) —
 * composite-key join entity, RolePermissionAssignment pattern.
 */
@Entity
@Table(name = "tour_package_tags")
public class TourPackageTag {

    @EmbeddedId
    private TourPackageTagId id;

    @MapsId("tourPackageId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tour_package_id", nullable = false)
    private TourPackage tourPackage;

    @MapsId("tagId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tag_id", nullable = false)
    private Tag tag;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        if (id == null && tourPackage != null && tag != null) {
            id = new TourPackageTagId(tourPackage.getId(), tag.getId());
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    public TourPackageTagId getId() {
        return id;
    }

    public void setId(TourPackageTagId id) {
        this.id = id;
    }

    public TourPackage getTourPackage() {
        return tourPackage;
    }

    public void setTourPackage(TourPackage tourPackage) {
        this.tourPackage = tourPackage;
    }

    public Tag getTag() {
        return tag;
    }

    public void setTag(Tag tag) {
        this.tag = tag;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}

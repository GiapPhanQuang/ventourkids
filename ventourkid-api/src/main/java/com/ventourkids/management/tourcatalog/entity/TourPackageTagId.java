package com.ventourkids.management.tourcatalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Composite key for the tour package ↔ tag join table — mirrors the
 * RolePermissionId pattern from the identity feature.
 */
@Embeddable
public class TourPackageTagId implements Serializable {

    @Column(name = "tour_package_id", nullable = false)
    private UUID tourPackageId;

    @Column(name = "tag_id", nullable = false)
    private UUID tagId;

    public TourPackageTagId() {
    }

    public TourPackageTagId(UUID tourPackageId, UUID tagId) {
        this.tourPackageId = tourPackageId;
        this.tagId = tagId;
    }

    public UUID getTourPackageId() {
        return tourPackageId;
    }

    public void setTourPackageId(UUID tourPackageId) {
        this.tourPackageId = tourPackageId;
    }

    public UUID getTagId() {
        return tagId;
    }

    public void setTagId(UUID tagId) {
        this.tagId = tagId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TourPackageTagId other)) {
            return false;
        }
        return Objects.equals(tourPackageId, other.tourPackageId) && Objects.equals(tagId, other.tagId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tourPackageId, tagId);
    }
}

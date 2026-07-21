package com.ventourkids.management.tourcatalog.entity;

import java.time.Instant;

/**
 * Legacy tour package tag join entity — table dropped. Tags now stored as text[] on tour_packages.
 * Stub retained for compile compatibility.
 */
public class TourPackageTag {

    private TourPackageTagId id = new TourPackageTagId();
    private TourPackage tourPackage;
    private Tag tag;
    private Instant updatedAt;

    public TourPackageTagId getId() { return id; }
    public void setId(TourPackageTagId id) { this.id = id; }
    public TourPackage getTourPackage() { return tourPackage; }
    public void setTourPackage(TourPackage tourPackage) { this.tourPackage = tourPackage; }
    public Tag getTag() { return tag; }
    public void setTag(Tag tag) { this.tag = tag; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}

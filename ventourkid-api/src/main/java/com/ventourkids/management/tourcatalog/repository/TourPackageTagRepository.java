package com.ventourkids.management.tourcatalog.repository;

import com.ventourkids.management.tourcatalog.entity.TourPackageTag;
import com.ventourkids.management.tourcatalog.entity.TourPackageTagId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Repository for tour package ↔ tag assignments.
 */
public interface TourPackageTagRepository extends JpaRepository<TourPackageTag, TourPackageTagId> {

    List<TourPackageTag> findByTourPackage_Id(UUID tourPackageId);
}

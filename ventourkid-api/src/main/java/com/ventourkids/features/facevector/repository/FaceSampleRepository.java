package com.ventourkids.features.facevector.repository;

import com.ventourkids.features.facevector.entity.FaceSample;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface FaceSampleRepository extends JpaRepository<FaceSample, UUID> {
    long countByFaceProfileId(UUID faceProfileId);
}

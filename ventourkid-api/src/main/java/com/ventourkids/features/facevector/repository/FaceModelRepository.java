package com.ventourkids.features.facevector.repository;

import com.ventourkids.features.facevector.entity.FaceModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface FaceModelRepository extends JpaRepository<FaceModel, UUID> {
    Optional<FaceModel> findFirstByActiveTrueOrderByCreatedAtDesc();

    Optional<FaceModel> findByModelNameAndModelVersion(String modelName, String modelVersion);
}

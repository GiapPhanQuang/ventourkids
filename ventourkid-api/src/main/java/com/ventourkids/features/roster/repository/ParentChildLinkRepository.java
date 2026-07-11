package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.ParentChildLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ParentChildLinkRepository extends JpaRepository<ParentChildLink, UUID> {
    List<ParentChildLink> findByParentProfileIdAndStatus(UUID parentProfileId, String status);
}

package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.ContractTemplateClause;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ContractTemplateClauseRepository extends JpaRepository<ContractTemplateClause, UUID> {
    List<ContractTemplateClause> findByTemplate_IdOrderBySortOrderAsc(UUID templateId);
}
